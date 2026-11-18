package com.shiftrescue.rosterimport;

import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.ShiftSlot;
import com.shiftrescue.domain.Volunteer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

/** Reads a bounded CSV bundle into the same validated roster used by the demo. */
public final class RosterCsvImport {
    public static final int MAX_FILE_BYTES = 128 * 1024;
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,63}");
    private static final List<String> VOLUNTEER_COLUMNS = List.of("volunteer_id", "display_name", "skills");
    private static final List<String> SHIFT_COLUMNS = List.of(
            "shift_id", "role", "start_at", "end_at", "required_skills", "assigned_volunteer_id");
    private static final List<String> AVAILABILITY_COLUMNS = List.of("volunteer_id", "shift_id");

    private RosterCsvImport() {}

    public static Preview preview(String eventName, String zoneName, byte[] volunteerCsv,
                                  byte[] shiftCsv, byte[] availabilityCsv) {
        String name = text(eventName.strip(), "Event name");
        if (!ZoneId.getAvailableZoneIds().contains(zoneName.strip())) {
            throw new InvalidImport("Time zone. Enter an IANA zone such as America/Chicago.");
        }
        ZoneId zone = ZoneId.of(zoneName.strip());

        Map<String, PersonRow> people = new LinkedHashMap<>();
        for (Row row : rows("volunteers.csv", volunteerCsv, VOLUNTEER_COLUMNS, 100)) {
            String id = row.id(0);
            PersonRow person = new PersonRow(text(row.value(1), row.location(1)), row.skills(2), new HashSet<>());
            if (people.putIfAbsent(id, person) != null) {
                throw row.invalid(0, "This volunteer ID is already listed.");
            }
        }
        if (people.isEmpty()) {
            throw new InvalidImport("volunteers.csv. Add at least one volunteer.");
        }

        List<Row> shiftRows = rows("shifts.csv", shiftCsv, SHIFT_COLUMNS, 100);
        if (shiftRows.isEmpty()) {
            throw new InvalidImport("shifts.csv. Add at least one shift.");
        }
        String file = "shifts.csv";
        OffsetDateTime firstStart = shiftRows.getFirst().time(2, zone);
        LocalDate date = firstStart.toLocalDate();
        ZoneOffset offset = firstStart.getOffset();
        Map<String, ShiftSlot> slots = new LinkedHashMap<>();
        Map<String, String> assignments = new LinkedHashMap<>();
        for (Row row : shiftRows) {
            String id = row.id(0);
            if (slots.containsKey(id)) {
                throw row.invalid(0, "This shift ID is already listed.");
            }
            OffsetDateTime start = row.time(2, zone);
            OffsetDateTime end = row.time(3, zone);
            requireEventWindow(row, 2, start, date, offset);
            requireEventWindow(row, 3, end, date, offset);
            if (!end.isAfter(start)) {
                throw row.invalid(3, "The shift must end after it starts.");
            }
            String assignee = row.id(5);
            if (!people.containsKey(assignee)) {
                throw row.invalid(5, "This volunteer ID is missing from volunteers.csv.");
            }
            slots.put(id, new ShiftSlot(id, text(row.value(1), row.location(1)), start.toLocalTime(),
                    end.toLocalTime(), row.skills(4)));
            assignments.put(id, assignee);
        }

        for (Row row : rows("availability.csv", availabilityCsv, AVAILABILITY_COLUMNS, 10_000)) {
            PersonRow person = people.get(row.id(0));
            String slot = row.id(1);
            if (person == null) {
                throw row.invalid(0, "This volunteer ID is missing from volunteers.csv.");
            }
            if (!slots.containsKey(slot)) {
                throw row.invalid(1, "This shift ID is missing from shifts.csv.");
            }
            if (!person.availability().add(slot)) {
                throw row.invalid(1, "This volunteer and shift pair is already listed.");
            }
        }
        List<Volunteer> volunteers = people.entrySet().stream().map(entry -> new Volunteer(
                entry.getKey(), entry.getValue().name(), entry.getValue().skills(),
                entry.getValue().availability())).toList();
        try {
            return new Preview(name, date, zone, offset, new Roster(new ArrayList<>(slots.values()), volunteers, assignments));
        } catch (Roster.InvalidOriginalAssignment failure) {
            var violation = failure.violation();
            int index = new ArrayList<>(slots.keySet()).indexOf(violation.slotId());
            if (index >= 0) {
                throw shiftRows.get(index).invalid(5, violation.message());
            }
            throw new InvalidImport(file + ". " + violation.message());
        }
    }

    private static List<Row> rows(String file, byte[] data, List<String> columns, int maxRows) {
        if (data.length > MAX_FILE_BYTES) {
            throw new InvalidImport(file + ". The maximum file size is 128 KiB.");
        }
        String decoded;
        try {
            decoded = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
        } catch (CharacterCodingException failure) {
            throw new InvalidImport(file + ". Save the file as UTF-8.");
        }
        if (decoded.startsWith("\uFEFF")) {
            decoded = decoded.substring(1);
        }
        List<Row> rows = new ArrayList<>();
        long recordNumber = 1;
        try (CSVParser parser = CSVParser.parse(decoded, CSVFormat.RFC4180)) {
            var records = parser.iterator();
            if (!records.hasNext() || !records.next().toList().equals(columns)) {
                throw new InvalidImport(file + " · record 1. Expected columns " + String.join(", ", columns) + ".");
            }
            recordNumber++;
            while (records.hasNext()) {
                if (rows.size() == maxRows) {
                    throw new InvalidImport(file + ". This file exceeds " + maxRows + " data records.");
                }
                CSVRecord record = records.next();
                if (record.size() != columns.size()) {
                    throw new InvalidImport(file + " · record " + recordNumber + ". The number of fields is incorrect.");
                }
                rows.add(new Row(file, columns, record, recordNumber));
                recordNumber++;
            }
        } catch (IOException | UncheckedIOException failure) {
            throw new InvalidImport(file + " · record " + recordNumber + ". The CSV could not be read. Check commas and quotes.");
        }
        return rows;
    }

    private static void requireEventWindow(Row row, int column, OffsetDateTime time, LocalDate date, ZoneOffset offset) {
        if (!time.toLocalDate().equals(date) || !time.getOffset().equals(offset)) {
            throw row.invalid(column, "Use one local date and UTC offset for the whole event.");
        }
    }

    private static String text(String value, String location) {
        if (value.isBlank() || value.length() > 100 || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new InvalidImport(location + ". Enter text between 1 and 100 characters on one line.");
        }
        return value;
    }

    public record Preview(String name, LocalDate date, ZoneId zone, ZoneOffset offset, Roster roster) {}

    public static final class InvalidImport extends IllegalArgumentException {
        InvalidImport(String message) {
            super(message);
        }
    }

    private record PersonRow(String name, Set<String> skills, Set<String> availability) {}

    private record Row(String file, List<String> columns, CSVRecord record, long number) {
        String location(int column) {
            return file + " · record " + number + " · " + columns.get(column);
        }

        InvalidImport invalid(int column, String reason) {
            return new InvalidImport(location(column) + ". " + reason);
        }

        String value(int column) {
            return record.get(column).strip();
        }

        String id(int column) {
            String value = value(column);
            if (!ID.matcher(value).matches()) {
                throw invalid(column, "Use 1–64 letters, digits, underscores or hyphens, starting with a letter or digit.");
            }
            return value;
        }

        Set<String> skills(int column) {
            if (value(column).isEmpty()) {
                return Set.of();
            }
            Set<String> skills = new HashSet<>();
            for (String skill : value(column).split("\\|", -1)) {
                if (!ID.matcher(skill).matches() || !skills.add(skill)) {
                    throw invalid(column, "Use unique skill IDs separated by |, without spaces.");
                }
            }
            return skills;
        }

        OffsetDateTime time(int column, ZoneId zone) {
            try {
                OffsetDateTime value = OffsetDateTime.parse(value(column));
                if (value.getSecond() == 0 && value.getNano() == 0
                        && zone.getRules().isValidOffset(value.toLocalDateTime(), value.getOffset())) {
                    return value;
                }
            } catch (DateTimeException failure) {
                // Report the same actionable message for malformed or inconsistent timestamps.
            }
            throw invalid(column, "Use a date and time to the minute with a UTC offset valid for the event time zone.");
        }
    }
}
