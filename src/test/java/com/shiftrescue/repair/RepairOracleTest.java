package com.shiftrescue.repair;

import com.shiftrescue.domain.*;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class RepairOracleTest {
    @Test
    void completedSearchMatchesEnumerationAcrossSmallRosters() {
        Random random = new Random(31027);
        for (int sample = 0; sample < 80; sample++) {
            Scenario scenario = instance(random, sample);
            int minimum = enumerate(scenario, new HashMap<>(), 0);
            var result = new RepairSolver(scenario, new SearchLimits(10_000, Long.MAX_VALUE), () -> 0L).solve();
            if (minimum == Integer.MAX_VALUE) {
                assertThat(result.status()).as("sample %s", sample).isEqualTo(RepairResult.Status.INFEASIBLE);
            } else {
                assertThat(result.status()).as("sample %s", sample).isEqualTo(RepairResult.Status.OPTIMAL);
                var proposal = result.proposal().orElseThrow();
                assertThat(AssignmentValidator.validateComplete(scenario, proposal.assignment())).isEmpty();
                assertThat(proposal.changedSlots()).as("sample %s", sample).isEqualTo(minimum);
            }
        }
    }

    // Enumerate every vector, checking constraints only at the leaf.
    private int enumerate(Scenario scenario, Map<String, String> assignments, int index) {
        var roster = scenario.roster();
        if (index == roster.slots().size()) {
            if (!AssignmentValidator.validateComplete(scenario, assignments).isEmpty()) {
                return Integer.MAX_VALUE;
            }
            return (int) assignments.entrySet().stream()
                    .filter(e -> !e.getValue().equals(roster.originalAssignment().get(e.getKey()))).count();
        }
        String slot = roster.slots().get(index).id();
        int cheapest = Integer.MAX_VALUE;
        for (Volunteer person : roster.volunteers()) {
            assignments.put(slot, person.id());
            cheapest = Math.min(cheapest, enumerate(scenario, assignments, index + 1));
        }
        assignments.remove(slot);
        return cheapest;
    }

    private Scenario instance(Random random, int sample) {
        List<ShiftSlot> slots = new ArrayList<>();
        List<Volunteer> people = new ArrayList<>();
        Map<String, String> baseline = new HashMap<>();
        Set<String> locks = new HashSet<>();
        int count = 2 + sample % 3;
        for (int i = 0; i < count; i++) {
            int start = 9 + random.nextInt(3);
            String id = "s" + i;
            slots.add(new ShiftSlot(id, id, LocalTime.of(start, 0), LocalTime.of(start + 1, 0), Set.of()));
            baseline.put(id, "p" + i);
            if (random.nextInt(5) == 0) {
                locks.add(id);
            }
        }
        for (int i = 0; i < 4; i++) {
            Set<String> available = new HashSet<>();
            for (int j = 0; j < count; j++) {
                if (i == j || random.nextBoolean()) {
                    available.add("s" + j);
                }
            }
            people.add(new Volunteer("p" + i, "Person " + i, Set.of(), available));
        }
        Roster roster = new Roster(slots, people, baseline);
        Set<String> cancellation = new HashSet<>();
        if (sample % 7 != 0) {
            int first = random.nextInt(count);
            cancellation.add("p" + first);
            if (sample % 2 == 0) {
                cancellation.add("p" + (first + 1) % count);
            }
        }
        return new Scenario(roster, cancellation, locks);
    }
}
