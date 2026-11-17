package com.shiftrescue.domain;

import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.shiftrescue.demo.DemoRosterFactory;
import com.shiftrescue.domain.Violation.Code;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;

class AssignmentValidatorTest {

    private final Roster demo = DemoRosterFactory.create();

    @Test
    void verifiesManualChainAndCountsChangesAgainstTheOriginal() {
        Scenario scenario = new Scenario(demo, Optional.of("alex"), Set.of());
        Map<String, String> manualChain = Map.of(
                "desk", "bea", "registration", "chen", "av", "dev",
                "setup", "eli", "floor", "farah", "teardown", "gio");
        Map<String, String> proposal = new HashMap<>(manualChain);

        assertThat(AssignmentValidator.validateComplete(scenario, proposal)).isEmpty();
        assertThat(AssignmentValidator.countChangedSlots(demo, proposal)).isEqualTo(3);
        assertThat(AssignmentValidator.countChangedSlots(demo, demo.originalAssignment())).isZero();
        assertThat(proposal).isEqualTo(manualChain);
        assertThat(scenario.currentAssignment()).doesNotContainKey("desk").hasSize(5);
        assertThat(demo.originalAssignment()).containsEntry("desk", "alex");
    }

    @Test
    void reportsUnknownSlotsMissingCoverageAndUnknownVolunteersById() {
        Map<String, String> proposal = new HashMap<>(demo.originalAssignment());
        proposal.remove("desk");
        proposal.put("av", "unknown");
        proposal.put("unknown-slot", "alex");

        assertThat(AssignmentValidator.validateComplete(new Scenario(demo, Optional.empty(), Set.of()), proposal))
                .extracting(Violation::code, Violation::slotId, Violation::volunteerId)
                .containsExactly(
                        tuple(Code.UNKNOWN_SLOT, "unknown-slot", "alex"),
                        tuple(Code.UNKNOWN_VOLUNTEER, "av", "unknown"),
                        tuple(Code.MISSING_ASSIGNMENT, "desk", null));
        assertThatIllegalArgumentException().isThrownBy(() -> AssignmentValidator.countChangedSlots(demo, proposal));
    }

    @Test
    void rejectsNullAssigneesAtTheAssignmentBoundary() {
        Map<String, String> proposal = new HashMap<>(demo.originalAssignment());
        proposal.put("av", null);

        assertThatNullPointerException().isThrownBy(() -> AssignmentValidator.validateComplete(
                new Scenario(demo, Optional.empty(), Set.of()), proposal));
    }

    @Test
    void rejectsCancelledPeopleAndChangesToLockedSlots() {
        Scenario scenario = new Scenario(demo, Optional.of("alex"), Set.of("registration"));
        assertThat(AssignmentValidator.validateComplete(scenario, demo.originalAssignment()))
                .extracting(Violation::code, Violation::slotId, Violation::volunteerId)
                .containsExactly(tuple(Code.CANCELLED_VOLUNTEER, "desk", "alex"));

        Map<String, String> chain = Map.of(
                "desk", "bea", "registration", "chen", "av", "dev",
                "setup", "eli", "floor", "farah", "teardown", "gio");
        assertThat(AssignmentValidator.validateComplete(scenario, chain))
                .extracting(Violation::code, Violation::slotId, Violation::volunteerId)
                .containsExactly(tuple(Code.LOCKED_SLOT_CHANGED, "registration", "chen"));
    }

    @Test
    void requiresEverySkillAndExplicitSlotAvailability() {
        ShiftSlot desk = new ShiftSlot("desk", "Help desk", LocalTime.of(10, 0), LocalTime.of(11, 0),
                Set.of("support", "radio"));
        Volunteer original = new Volunteer("original", "Original", Set.of("support", "radio"), Set.of("desk"));
        Volunteer missingRadio = new Volunteer("partial", "Partial", Set.of("support"), Set.of("desk"));
        Volunteer unavailable = new Volunteer("unavailable", "Unavailable", Set.of("support", "radio"), Set.of());
        Roster roster = new Roster(List.of(desk), List.of(original, missingRadio, unavailable), Map.of("desk", "original"));
        Scenario sameRoster = new Scenario(roster, Optional.empty(), Set.of());

        assertThat(AssignmentValidator.validateComplete(sameRoster, Map.of("desk", "partial")))
                .extracting(Violation::code, Violation::slotId, Violation::volunteerId)
                .containsExactly(tuple(Code.MISSING_SKILLS, "desk", "partial"));
        assertThat(AssignmentValidator.validateComplete(sameRoster, Map.of("desk", "unavailable")))
                .extracting(Violation::code, Violation::slotId, Violation::volunteerId)
                .containsExactly(tuple(Code.UNAVAILABLE, "desk", "unavailable"));
    }

    @Test
    void checksEveryOverlapPairAndAllowsAdjacentSlots() {
        ShiftSlot early = new ShiftSlot("early", "Early", LocalTime.of(9, 0), LocalTime.of(10, 0), Set.of());
        ShiftSlot longSlot = new ShiftSlot("long", "Long", LocalTime.of(9, 0), LocalTime.of(12, 0), Set.of());
        ShiftSlot late = new ShiftSlot("late", "Late", LocalTime.of(10, 0), LocalTime.of(11, 0), Set.of());
        Volunteer sam = new Volunteer("sam", "Sam", Set.of(), Set.of("early", "long", "late"));
        Volunteer lee = new Volunteer("lee", "Lee", Set.of(), Set.of("long"));
        Roster roster = new Roster(List.of(late, longSlot, early), List.of(sam, lee),
                Map.of("early", "sam", "long", "lee", "late", "sam"));
        Scenario scenario = new Scenario(roster, Optional.empty(), Set.of());

        assertThat(AssignmentValidator.validateComplete(scenario, roster.originalAssignment())).isEmpty();
        assertThat(AssignmentValidator.validateComplete(scenario, Map.of("early", "sam", "long", "sam", "late", "sam")))
                .extracting(Violation::code, Violation::slotId, Violation::volunteerId, Violation::conflictingSlotId)
                .containsExactly(
                        tuple(Code.OVERLAP, "long", "sam", "early"),
                        tuple(Code.OVERLAP, "late", "sam", "long"));
    }

    @Test
    void acceptsAnEmptyRoster() {
        Roster roster = new Roster(List.of(), List.of(), Map.of());

        assertThat(AssignmentValidator.validateComplete(new Scenario(roster, Optional.empty(), Set.of()), Map.of())).isEmpty();
        assertThat(AssignmentValidator.countChangedSlots(roster, Map.of())).isZero();
    }
}
