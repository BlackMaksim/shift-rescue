package com.shiftrescue.domain;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.shiftrescue.demo.DemoRosterFactory;
import com.shiftrescue.domain.Violation.Code;
import org.junit.jupiter.api.Test;

import static com.shiftrescue.domain.AssignmentValidator.validateDirectReplacement;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class DirectReplacementTest {

    private final Roster demo = DemoRosterFactory.create();

    @Test
    void explainsMissingSkillOverlapAndUnavailableSlotSeparately() {
        Scenario cancelledAlex = new Scenario(demo, Optional.of("alex"), Set.of());
        List<Violation> dev = validateDirectReplacement(cancelledAlex, "desk", "dev");
        assertThat(dev).extracting(Violation::code, Violation::slotId, Violation::volunteerId)
                .containsExactly(tuple(Code.MISSING_SKILLS, "desk", "dev"));
        assertThat(dev.getFirst().message()).contains("Dev", "Help desk", "support");

        List<Violation> bea = validateDirectReplacement(cancelledAlex, "desk", "bea");
        assertThat(bea).extracting(Violation::code, Violation::slotId, Violation::volunteerId, Violation::conflictingSlotId)
                .containsExactly(tuple(Code.OVERLAP, "desk", "bea", "registration"));
        assertThat(bea.getFirst().message()).contains("Bea", "Help desk", "Registration");

        assertThat(validateDirectReplacement(cancelledAlex, "desk", "hana"))
                .extracting(Violation::code, Violation::slotId, Violation::volunteerId)
                .containsExactly(tuple(Code.UNAVAILABLE, "desk", "hana"));
        assertThat(cancelledAlex.currentAssignment()).doesNotContainKey("desk").hasSize(5);
        assertThat(demo.originalAssignment()).containsEntry("desk", "alex");
    }

    @Test
    void acceptsHanaForFloorSupportWithoutFillingTheVacancy() {
        Scenario cancelledFarah = new Scenario(demo, Optional.of("farah"), Set.of());
        Map<String, String> before = cancelledFarah.currentAssignment();

        assertThat(validateDirectReplacement(cancelledFarah, "floor", "hana")).isEmpty();
        assertThat(cancelledFarah.currentAssignment()).isEqualTo(before).doesNotContainKey("floor");
        assertThat(demo.originalAssignment()).containsEntry("floor", "farah");
    }

    @Test
    void rejectsFilledAndLockedSlotsAndTheCancelledVolunteer() {
        Scenario cancelledAlex = new Scenario(demo, Optional.of("alex"), Set.of());
        assertThat(validateDirectReplacement(cancelledAlex, "registration", "chen"))
                .extracting(Violation::code, Violation::slotId)
                .containsExactly(tuple(Code.SLOT_ALREADY_FILLED, "registration"));
        assertThat(validateDirectReplacement(cancelledAlex, "desk", "alex"))
                .extracting(Violation::code, Violation::volunteerId)
                .containsExactly(tuple(Code.CANCELLED_VOLUNTEER, "alex"));

        Scenario cancelledAndLocked = new Scenario(demo, Optional.of("farah"), Set.of("floor"));
        List<Violation> locked = validateDirectReplacement(cancelledAndLocked, "floor", "hana");
        assertThat(locked).extracting(Violation::code, Violation::slotId, Violation::volunteerId)
                .containsExactly(tuple(Code.LOCKED_SLOT_CHANGED, "floor", "hana"));
        assertThat(locked.getFirst().message()).contains("Floor support", "locked", "Farah", "cancelled");
        assertThat(cancelledAndLocked.lockedSlotIds()).containsExactly("floor");
        assertThat(cancelledAndLocked.currentAssignment()).doesNotContainKey("floor");
    }

    @Test
    void rejectsUnknownIdsBeforeCheckingFit() {
        Scenario cancelledAlex = new Scenario(demo, Optional.of("alex"), Set.of());

        assertThat(validateDirectReplacement(cancelledAlex, "unknown", "bea"))
                .extracting(Violation::code, Violation::slotId)
                .containsExactly(tuple(Code.UNKNOWN_SLOT, "unknown"));
        assertThat(validateDirectReplacement(cancelledAlex, "desk", "unknown"))
                .extracting(Violation::code, Violation::slotId, Violation::volunteerId)
                .containsExactly(tuple(Code.UNKNOWN_VOLUNTEER, "desk", "unknown"));
    }

    @Test
    void checksJustTheChosenVacancyAndChecksBothOfTheCandidatesCurrentSlots() {
        ShiftSlot setup = new ShiftSlot("setup", "Setup", LocalTime.of(8, 0), LocalTime.of(9, 0), Set.of());
        ShiftSlot first = new ShiftSlot("first", "First", LocalTime.of(9, 0), LocalTime.of(10, 0), Set.of());
        ShiftSlot second = new ShiftSlot("second", "Second", LocalTime.of(10, 0), LocalTime.of(11, 0), Set.of());
        ShiftSlot workshop = new ShiftSlot("workshop", "Workshop", LocalTime.of(10, 30), LocalTime.of(11, 30), Set.of());
        Volunteer sam = new Volunteer("sam", "Sam", Set.of(), Set.of("first", "second"));
        Volunteer lee = new Volunteer("lee", "Lee", Set.of(), Set.of("setup", "first", "second", "workshop"));
        Map<String, String> original = Map.of("setup", "lee", "first", "sam", "second", "sam", "workshop", "lee");
        Roster roster = new Roster(List.of(workshop, second, first, setup), List.of(sam, lee), original);
        Scenario cancelledSam = new Scenario(roster, Optional.of("sam"), Set.of());

        assertThat(validateDirectReplacement(cancelledSam, "first", "lee")).isEmpty();
        assertThat(validateDirectReplacement(cancelledSam, "second", "lee"))
                .extracting(Violation::code, Violation::slotId, Violation::volunteerId, Violation::conflictingSlotId)
                .containsExactly(tuple(Code.OVERLAP, "second", "lee", "workshop"));
        assertThat(cancelledSam.currentAssignment()).isEqualTo(Map.of("setup", "lee", "workshop", "lee"));
        assertThat(roster.originalAssignment()).isEqualTo(original);
    }
}
