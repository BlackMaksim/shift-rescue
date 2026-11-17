package com.shiftrescue.domain;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RosterTest {

    private static final ShiftSlot FIRST = slot("first", 9, 10);
    private static final ShiftSlot SECOND = slot("second", 10, 11);
    private static final Volunteer ONE = new Volunteer("one", "One", Set.of("support"), Set.of("first", "second"));

    @Test
    void copiesInputsAndOrdersSlotsByStartEndAndId() {
        ShiftSlot shorter = slot("z-short", 9, 10);
        ShiftSlot longer = slot("a-long", 9, 11);
        Set<String> skills = new HashSet<>(Set.of("support"));
        Set<String> availability = new HashSet<>(Set.of("first", "z-short", "a-long", "second"));
        Volunteer two = new Volunteer("two", "Two", skills, availability);
        Volunteer three = new Volunteer("three", "Three", Set.of("support"), Set.of("a-long"));
        List<ShiftSlot> slots = new ArrayList<>(List.of(SECOND, longer, shorter, FIRST));
        List<Volunteer> volunteers = new ArrayList<>(List.of(two, three, ONE));
        Map<String, String> original = new HashMap<>(Map.of(
                "first", "one", "z-short", "two", "a-long", "three", "second", "one"));

        Roster roster = new Roster(slots, volunteers, original);
        slots.clear();
        volunteers.clear();
        original.clear();
        skills.clear();
        availability.clear();

        assertThat(roster.slots()).extracting(ShiftSlot::id).containsExactly("first", "z-short", "a-long", "second");
        assertThat(roster.volunteers()).extracting(Volunteer::id).containsExactly("one", "three", "two");
        assertThat(roster.originalAssignment().keySet()).containsExactly("first", "z-short", "a-long", "second");
        assertThat(roster.volunteer("two").skills()).containsExactly("support");
        assertThat(roster.volunteer("two").availableSlotIds()).containsExactlyInAnyOrder("first", "z-short", "a-long", "second");
        assertThatThrownBy(() -> roster.originalAssignment().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> roster.slots().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void rejectsDuplicateIdsBeforeIndexing() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Roster(List.of(FIRST, FIRST), List.of(ONE), Map.of()))
                .withMessageContaining("Duplicate slot ID");
        assertThatIllegalArgumentException().isThrownBy(() -> new Roster(
                List.of(FIRST, SECOND), List.of(ONE, new Volunteer("one", "Other", Set.of(), Set.of())), Map.of()))
                .withMessageContaining("Duplicate volunteer ID");
    }

    @Test
    void requiresKnownSlotsAndOriginalVolunteers() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Roster(List.of(FIRST), List.of(ONE), Map.of("first", "one")))
                .withMessageContaining("unknown availability slot");
        assertThatIllegalArgumentException().isThrownBy(() -> new Roster(List.of(FIRST, SECOND), List.of(ONE), Map.of("first", "one")));
        assertThatIllegalArgumentException().isThrownBy(() -> new Roster(
                List.of(FIRST, SECOND), List.of(ONE), Map.of("first", "one", "other", "one")));
        assertThatIllegalArgumentException().isThrownBy(() -> new Roster(
                List.of(FIRST, SECOND), List.of(ONE), Map.of("first", "one", "second", "unknown")));
    }

    @Test
    void requiresSkillsAvailabilityAndNonOverlappingOriginalAssignments() {
        Volunteer unskilled = new Volunteer("one", "One", Set.of(), Set.of("first"));
        Volunteer unavailable = new Volunteer("one", "One", Set.of("support"), Set.of());
        ShiftSlot overlapping = new ShiftSlot("second", "Second", LocalTime.of(9, 45), LocalTime.of(11, 0), Set.of("support"));

        assertThatIllegalArgumentException().isThrownBy(() -> new Roster(List.of(FIRST), List.of(unskilled), Map.of("first", "one")));
        assertThatIllegalArgumentException().isThrownBy(() -> new Roster(List.of(FIRST), List.of(unavailable), Map.of("first", "one")));
        assertThatIllegalArgumentException().isThrownBy(() -> new Roster(
                List.of(FIRST, overlapping), List.of(ONE), Map.of("first", "one", "second", "one")))
                .withMessageContaining("overlap");
        assertThat(FIRST.overlaps(SECOND)).isFalse();
        assertThat(SECOND.overlaps(FIRST)).isFalse();
        assertThat(FIRST.overlaps(overlapping)).isTrue();
        assertThat(overlapping.overlaps(FIRST)).isTrue();
    }

    @Test
    void requiresNonblankIdsAndWholeMinuteTimesWithinOneDay() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Volunteer(" ", "One", Set.of(), Set.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> slot("night", 23, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> slot("zero", 9, 9));
        assertThatIllegalArgumentException().isThrownBy(() -> new ShiftSlot(
                "seconds", "Seconds", LocalTime.of(9, 0, 2), LocalTime.of(10, 0), Set.of()));
        assertThatNullPointerException().isThrownBy(() -> new Volunteer("one", "One", null, Set.of()));
        Map<String, String> original = new HashMap<>();
        original.put("first", null);
        assertThatNullPointerException().isThrownBy(() -> new Roster(List.of(FIRST, SECOND), List.of(ONE), original));
    }

    @Test
    void keepsLocksAndOriginalAssignmentWhenCancellationRemovesTwoSlots() {
        Roster roster = new Roster(List.of(FIRST, SECOND), List.of(ONE), Map.of("first", "one", "second", "one"));
        Set<String> locks = new HashSet<>(Set.of("first"));
        Scenario scenario = new Scenario(roster, Optional.of("one"), locks);
        locks.clear();

        assertThat(scenario.lockedSlotIds()).containsExactly("first");
        assertThat(scenario.currentAssignment()).isEmpty();
        assertThat(roster.originalAssignment()).isEqualTo(Map.of("first", "one", "second", "one"));
        assertThatIllegalArgumentException().isThrownBy(() -> new Scenario(roster, Optional.of("unknown"), Set.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new Scenario(roster, Optional.empty(), Set.of("unknown")));
    }

    private static ShiftSlot slot(String id, int start, int end) {
        return new ShiftSlot(id, id, LocalTime.of(start, 0), LocalTime.of(end, 0), Set.of("support"));
    }
}
