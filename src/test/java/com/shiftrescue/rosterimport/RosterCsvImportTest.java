package com.shiftrescue.rosterimport;

import com.shiftrescue.domain.Scenario;
import com.shiftrescue.repair.RepairResult;
import com.shiftrescue.repair.RepairService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RosterCsvImportTest {
    private static final String ZONE = "America/Chicago";

    @Test
    void buildsAValidatedRosterFromTheDownloadableExamples() throws IOException {
        var preview = read(
                "\uFEFF" + example("volunteers.csv"), example("shifts.csv"), example("availability.csv"));
        assertThat(preview.date()).isEqualTo(LocalDate.of(2026, 11, 18));
        assertThat(preview.zone()).isEqualTo(ZoneId.of(ZONE));
        assertThat(preview.roster().volunteer("lesia").displayName()).isEqualTo("Леся, координатор");
        assertThat(preview.roster().originalAssignment()).containsEntry("desk", "lesia").hasSize(2);

        var scenario = new Scenario(preview.roster(), Set.of("lesia"), Set.of());
        var result = new RepairService().repair(scenario);
        assertThat(result.status()).isEqualTo(RepairResult.Status.OPTIMAL);
        var proposal = result.proposal().orElseThrow();
        assertThat(proposal.changedSlots()).isEqualTo(1);
        assertThat(proposal.assignment()).containsEntry("desk", "sofia");
    }

    @Test
    void reportsWrongHeadersAndMalformedQuotedRecords() throws IOException {
        String shifts = example("shifts.csv");
        String availability = example("availability.csv");
        assertThatThrownBy(() -> read("wrong,display_name,skills\na,Example,support", shifts, availability))
                .hasMessageContaining("volunteers.csv · record 1");
        assertThatThrownBy(() -> read("volunteer_id,display_name,skills\na,\"Unclosed", shifts, availability))
                .hasMessageContaining("volunteers.csv · record 2")
                .hasMessageContaining("Check commas and quotes");
    }

    @Test
    void reportsDuplicateIdsAndUnrecognizedReferences() throws IOException {
        String volunteers = example("volunteers.csv");
        String shifts = example("shifts.csv");
        String availability = example("availability.csv");
        assertThatThrownBy(() -> read(volunteers.stripTrailing() + "\nlesia,Another person,support\n", shifts, availability))
                .hasMessageContaining("volunteers.csv · record 5 · volunteer_id");
        assertThatThrownBy(() -> read(volunteers, shifts.replace(",support,lesia", ",support,unknown"), availability))
                .hasMessageContaining("shifts.csv · record 2 · assigned_volunteer_id");
        assertThatThrownBy(() -> read(volunteers, shifts, availability.stripTrailing() + "\nlesia,unknown\n"))
                .hasMessageContaining("availability.csv · record 6 · shift_id");
        assertThatThrownBy(() -> read(volunteers, shifts, availability.stripTrailing() + "\nlesia,desk\n"))
                .hasMessageContaining("availability.csv · record 6 · shift_id")
                .hasMessageContaining("already listed");
    }

    @Test
    void validatesDatesOffsetsAndOverlapsInBaseline() throws IOException {
        String volunteers = example("volunteers.csv");
        String shifts = example("shifts.csv");
        String availability = example("availability.csv");
        assertThatThrownBy(() -> read(volunteers, shifts.replace("-06:00", "-05:00"), availability))
                .hasMessageContaining("shifts.csv · record 2 · start_at")
                .hasMessageContaining("valid for the event time zone");
        assertThatThrownBy(() -> read(volunteers, shifts.replace("T11:00", "T09:00"), availability))
                .hasMessageContaining("shifts.csv · record 2 · end_at");
        assertThatThrownBy(() -> read(volunteers, shifts.replace(",check-in,danylo", ",check-in,lesia"), availability))
                .hasMessageContaining("shifts.csv · record 3 · assigned_volunteer_id")
                .hasMessageContaining("overlaps");
    }

    @Test
    void rejectsMissingSkillsAndAvailabilityAtTheAssignmentRecord() throws IOException {
        String volunteers = example("volunteers.csv");
        String shifts = example("shifts.csv");
        String availability = example("availability.csv");
        assertThatThrownBy(() -> read(volunteers, shifts.replace(",support,lesia", ",video,lesia"), availability))
                .hasMessageContaining("shifts.csv · record 2 · assigned_volunteer_id")
                .hasMessageContaining("required skills");
        assertThatThrownBy(() -> read(volunteers, shifts, availability.replace("lesia,desk", "sofia,registration")))
                .hasMessageContaining("shifts.csv · record 2 · assigned_volunteer_id");
    }

    @Test
    void rejectsInvalidUtf8AndAnOversizedFile() {
        assertThatThrownBy(() -> RosterCsvImport.preview("Test", ZONE,
                new byte[]{(byte) 0xc3, 0x28}, new byte[0], new byte[0]))
                .hasMessageContaining("volunteers.csv. Save the file as UTF-8.");
        assertThatThrownBy(() -> RosterCsvImport.preview("Test", ZONE,
                new byte[RosterCsvImport.MAX_FILE_BYTES + 1], new byte[0], new byte[0]))
                .hasMessageContaining("128 KiB");
    }

    private static RosterCsvImport.Preview read(String volunteers, String shifts, String availability) {
        return RosterCsvImport.preview("Workshop", ZONE, volunteers.getBytes(StandardCharsets.UTF_8),
                shifts.getBytes(StandardCharsets.UTF_8), availability.getBytes(StandardCharsets.UTF_8));
    }

    private static String example(String file) throws IOException {
        try (var input = RosterCsvImportTest.class.getResourceAsStream("/static/import-examples/" + file)) {
            return new String(java.util.Objects.requireNonNull(input).readAllBytes(), StandardCharsets.UTF_8)
                    .replace("\r\n", "\n");
        }
    }
}
