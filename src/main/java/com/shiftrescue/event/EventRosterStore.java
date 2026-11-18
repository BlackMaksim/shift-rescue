package com.shiftrescue.event;

import com.shiftrescue.domain.AssignmentValidator;
import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.Scenario;
import com.shiftrescue.domain.ShiftSlot;
import com.shiftrescue.domain.Volunteer;
import com.shiftrescue.rosterimport.RosterCsvImport.Preview;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("postgres")
public class EventRosterStore {
    private final JdbcTemplate jdbc;

    public EventRosterStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void create(UUID id, Preview preview, String owner) {
        int inserted = jdbc.update("""
                INSERT INTO roster_event (id, name, event_date, time_zone, offset_seconds, owner_username)
                VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING
                """, id, preview.name(), preview.date(), preview.zone().getId(), preview.offset().getTotalSeconds(), owner);
        if (inserted == 0) {
            return;
        }

        Roster roster = preview.roster();
        jdbc.batchUpdate("""
                INSERT INTO event_volunteer (event_id, volunteer_id, display_name, skills)
                VALUES (?, ?, ?, string_to_array(?, '|'))
                """, roster.volunteers().stream()
                .map(person -> new Object[]{id, person.id(), person.displayName(), String.join("|", person.skills())})
                .toList());
        jdbc.batchUpdate("""
                INSERT INTO event_shift (event_id, shift_id, role, starts_at, ends_at, required_skills, assigned_volunteer_id)
                VALUES (?, ?, ?, ?, ?, string_to_array(?, '|'), ?)
                """, roster.slots().stream()
                .map(slot -> new Object[]{id, slot.id(), slot.role(), slot.start(), slot.end(),
                        String.join("|", slot.requiredSkills()), roster.originalAssignment().get(slot.id())})
                .toList());
        var availability = roster.volunteers().stream().flatMap(person -> person.availableSlotIds().stream()
                .map(slotId -> new Object[]{id, person.id(), slotId})).toList();
        if (!availability.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO event_availability (event_id, volunteer_id, shift_id) VALUES (?, ?, ?)", availability);
        }
    }

    public List<Summary> recent(String owner) {
        return jdbc.query("""
                SELECT id, name, event_date, time_zone, offset_seconds, version
                FROM roster_event WHERE owner_username = ? ORDER BY created_at DESC, id LIMIT 100
                """, (rs, row) -> summary(rs), owner);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<SavedEvent> find(UUID id, String owner) {
        var metadata = jdbc.query("""
                SELECT id, name, event_date, time_zone, offset_seconds, version FROM roster_event WHERE id = ? AND owner_username = ?
                """, (rs, row) -> summary(rs), id, owner);
        if (metadata.isEmpty()) {
            return Optional.empty();
        }
        var availability = new HashMap<String, Set<String>>();
        jdbc.query("SELECT volunteer_id, shift_id FROM event_availability WHERE event_id = ?", rs -> {
            availability.computeIfAbsent(rs.getString("volunteer_id"), key -> new HashSet<>()).add(rs.getString("shift_id"));
        }, id);
        List<Volunteer> volunteers = jdbc.query("""
                SELECT volunteer_id, display_name, skills FROM event_volunteer WHERE event_id = ?
                """, (rs, row) -> {
                    String volunteerId = rs.getString("volunteer_id");
                    return new Volunteer(volunteerId, rs.getString("display_name"), skills(rs, "skills"),
                            availability.getOrDefault(volunteerId, Set.of()));
                }, id);

        var shifts = new ArrayList<ShiftSlot>();
        Map<String, String> assignments = new HashMap<>();
        jdbc.query("""
                SELECT shift_id, role, starts_at, ends_at, required_skills, assigned_volunteer_id
                FROM event_shift WHERE event_id = ?
                """, rs -> {
                    String shiftId = rs.getString("shift_id");
                    shifts.add(new ShiftSlot(shiftId, rs.getString("role"), rs.getObject("starts_at", LocalTime.class),
                            rs.getObject("ends_at", LocalTime.class), skills(rs, "required_skills")));
                    assignments.put(shiftId, rs.getString("assigned_volunteer_id"));
                }, id);
        var cancelled = new HashSet<>(jdbc.queryForList(
                "SELECT volunteer_id FROM event_cancellation WHERE event_id = ?", String.class, id));
        return Optional.of(new SavedEvent(metadata.getFirst(), new Roster(shifts, volunteers, assignments), Set.copyOf(cancelled)));
    }

    /** Compare-and-set reserves the event row until every write in this transaction has committed. */
    @Transactional
    public boolean apply(RepairDraft draft, String owner) {
        int reserved = jdbc.update("UPDATE roster_event SET version = version + 1 WHERE id = ? AND version = ? AND owner_username = ?",
                draft.eventId(), draft.version(), owner);
        if (reserved == 0) {
            return false;
        }
        var saved = find(draft.eventId(), owner).orElseThrow();
        Roster roster = saved.roster();
        var scenario = new Scenario(roster, draft.cancellations(), draft.lockedSlots());
        var proposal = draft.proposal();
        if (!draft.cancellations().containsAll(saved.cancellations())
                || !AssignmentValidator.validateComplete(scenario, proposal.assignment()).isEmpty()
                || AssignmentValidator.countChangedSlots(roster, proposal.assignment()) != proposal.changedSlots()
                || (proposal.changedSlots() == 0 && draft.cancellations().equals(saved.cancellations()))) {
            throw new RejectedRepair();
        }

        var addedCancellations = draft.cancellations().stream().filter(id -> !saved.cancellations().contains(id)).sorted().toList();
        var changes = roster.slots().stream()
                .filter(slot -> !roster.originalAssignment().get(slot.id()).equals(proposal.assignment().get(slot.id())))
                .toList();
        if (!addedCancellations.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO event_cancellation (event_id, volunteer_id) VALUES (?, ?)",
                    addedCancellations.stream().map(id -> new Object[]{draft.eventId(), id}).toList());
        }
        if (!changes.isEmpty()) {
            jdbc.batchUpdate("UPDATE event_shift SET assigned_volunteer_id = ? WHERE event_id = ? AND shift_id = ?",
                    changes.stream().map(slot -> new Object[]{proposal.assignment().get(slot.id()), draft.eventId(), slot.id()}).toList());
        }
        var cancelledNames = addedCancellations.stream().map(id -> roster.volunteer(id).displayName()).toArray(String[]::new);
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO event_repair (id, event_id, version, actor, outcome, cancellations)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """);
            statement.setObject(1, draft.id());
            statement.setObject(2, draft.eventId());
            statement.setLong(3, saved.summary().version());
            statement.setString(4, owner.isEmpty() ? "Local session" : owner);
            statement.setString(5, draft.outcome().name());
            statement.setArray(6, connection.createArrayOf("text", cancelledNames));
            return statement;
        });
        if (!changes.isEmpty()) {
            jdbc.batchUpdate("""
                    INSERT INTO event_repair_shift (repair_id, shift_id, role, previous_name, replacement_name)
                    VALUES (?, ?, ?, ?, ?)
                    """, changes.stream().map(slot -> new Object[]{draft.id(), slot.id(), slot.role(),
                    roster.volunteer(roster.originalAssignment().get(slot.id())).displayName(),
                    roster.volunteer(proposal.assignment().get(slot.id())).displayName()}).toList());
        }
        return true;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<AuditEntry> history(UUID eventId, String owner) {
        var revisions = jdbc.query("""
                SELECT r.id, r.version, r.applied_at, r.actor, r.outcome, r.cancellations
                FROM event_repair r JOIN roster_event e ON e.id = r.event_id
                WHERE r.event_id = ? AND e.owner_username = ? ORDER BY r.version DESC LIMIT 100
                """, (rs, row) -> new AuditEntry(rs.getObject("id", UUID.class), rs.getLong("version"),
                        rs.getObject("applied_at", OffsetDateTime.class), rs.getString("actor"),
                        rs.getString("outcome"), arrayValues(rs, "cancellations"), List.of()), eventId, owner);
        if (revisions.isEmpty()) {
            return revisions;
        }
        var changes = new HashMap<UUID, List<ShiftChange>>();
        jdbc.query("""
                SELECT s.repair_id, s.role, s.previous_name, s.replacement_name FROM event_repair_shift s
                JOIN event_repair r ON r.id = s.repair_id
                WHERE r.event_id = ? AND r.version >= ?
                ORDER BY r.version DESC, s.shift_id
                """, rs -> {
            changes.computeIfAbsent(rs.getObject("repair_id", UUID.class), key -> new ArrayList<>())
                    .add(new ShiftChange(rs.getString("role"), rs.getString("previous_name"), rs.getString("replacement_name")));
        }, eventId, revisions.getLast().version());
        return revisions.stream().map(entry -> new AuditEntry(entry.id(), entry.version(), entry.appliedAt(), entry.actor(),
                entry.outcome(), entry.cancellations(), changes.getOrDefault(entry.id(), List.of()))).toList();
    }

    public static final class RejectedRepair extends RuntimeException {}

    public record AuditEntry(UUID id, long version, OffsetDateTime appliedAt, String actor, String outcome,
                             List<String> cancellations, List<ShiftChange> changes) {}

    public record ShiftChange(String role, String previousName, String replacementName) {}

    public void checkConnection() {
        jdbc.queryForObject("SELECT 1", Integer.class);
    }

    private static Summary summary(ResultSet rs) throws SQLException {
        return new Summary(rs.getObject("id", UUID.class), rs.getString("name"), rs.getObject("event_date", LocalDate.class),
                ZoneId.of(rs.getString("time_zone")), ZoneOffset.ofTotalSeconds(rs.getInt("offset_seconds")),
                rs.getLong("version"));
    }

    private static Set<String> skills(ResultSet rs, String column) throws SQLException {
        return Set.copyOf(arrayValues(rs, column));
    }

    private static List<String> arrayValues(ResultSet rs, String column) throws SQLException {
        var array = rs.getArray(column);
        try {
            return List.of((String[]) array.getArray());
        } finally {
            array.free();
        }
    }

    public record Summary(UUID id, String name, LocalDate date, ZoneId zone, ZoneOffset offset, long version) {}

    public record SavedEvent(Summary summary, Roster roster, Set<String> cancellations) {}
}
