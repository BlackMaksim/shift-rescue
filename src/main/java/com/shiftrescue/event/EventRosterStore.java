package com.shiftrescue.event;

import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.ShiftSlot;
import com.shiftrescue.domain.Volunteer;
import com.shiftrescue.rosterimport.RosterCsvImport.Preview;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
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
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("postgres")
public class EventRosterStore {
    private final JdbcTemplate jdbc;

    public EventRosterStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void create(UUID id, Preview preview) {
        int inserted = jdbc.update("""
                INSERT INTO roster_event (id, name, event_date, time_zone, offset_seconds)
                VALUES (?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING
                """, id, preview.name(), preview.date(), preview.zone().getId(), preview.offset().getTotalSeconds());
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

    public List<Summary> recent() {
        return jdbc.query("""
                SELECT id, name, event_date, time_zone, offset_seconds, version
                FROM roster_event ORDER BY created_at DESC, id LIMIT 100
                """, (rs, row) -> summary(rs));
    }

    @Transactional(readOnly = true)
    public Optional<SavedEvent> find(UUID id) {
        var metadata = jdbc.query("""
                SELECT id, name, event_date, time_zone, offset_seconds, version FROM roster_event WHERE id = ?
                """, (rs, row) -> summary(rs), id);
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
        return Optional.of(new SavedEvent(metadata.getFirst(), new Roster(shifts, volunteers, assignments)));
    }

    private static Summary summary(ResultSet rs) throws SQLException {
        return new Summary(rs.getObject("id", UUID.class), rs.getString("name"), rs.getObject("event_date", LocalDate.class),
                ZoneId.of(rs.getString("time_zone")), ZoneOffset.ofTotalSeconds(rs.getInt("offset_seconds")),
                rs.getLong("version"));
    }

    private static Set<String> skills(ResultSet rs, String column) throws SQLException {
        var array = rs.getArray(column);
        try {
            return Set.of((String[]) array.getArray());
        } finally {
            array.free();
        }
    }

    public record Summary(UUID id, String name, LocalDate date, ZoneId zone, ZoneOffset offset, long version) {}

    public record SavedEvent(Summary summary, Roster roster) {}
}
