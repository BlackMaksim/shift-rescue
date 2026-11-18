package com.shiftrescue.event;

import com.shiftrescue.event.EventRosterStore.SavedEvent;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.time.OffsetDateTime;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

public final class EventCsv {
    private EventCsv() {}

    public static String export(SavedEvent event) {
        var metadata = event.summary();
        var roster = event.roster();
        var output = new StringWriter();
        try (var csv = new CSVPrinter(output, CSVFormat.RFC4180)) {
            csv.printRecord("event_name", "version", "time_zone", "shift_id", "role", "start_at", "end_at",
                    "assigned_volunteer_id", "assigned_volunteer");
            for (var slot : roster.slots()) {
                var assignee = roster.volunteer(roster.originalAssignment().get(slot.id()));
                csv.printRecord(cell(metadata.name()), metadata.version(), metadata.zone(), slot.id(), cell(slot.role()),
                        OffsetDateTime.of(metadata.date(), slot.start(), metadata.offset()),
                        OffsetDateTime.of(metadata.date(), slot.end(), metadata.offset()),
                        assignee.id(), cell(assignee.displayName()));
            }
            return output.toString();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static String cell(String text) {
        String check = text.stripLeading();
        return !check.isEmpty() && "=+-@＝＋－＠".indexOf(check.charAt(0)) >= 0 ? "'" + text : text;
    }
}
