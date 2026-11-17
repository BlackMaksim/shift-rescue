package com.shiftrescue.repair;

import com.shiftrescue.domain.Scenario;
import com.shiftrescue.domain.ShiftSlot;
import com.shiftrescue.domain.Volunteer;
import com.shiftrescue.repair.RepairResult.Proposal;
import com.shiftrescue.repair.RepairResult.Status;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;

/** One instance per search. A node is counted only after both admission checks pass. */
final class RepairSolver {
    private final Scenario scenario;
    private final SearchLimits limits;
    private final LongSupplier clock;
    private final Map<ShiftSlot, List<String>> domains = new LinkedHashMap<>();
    private final Map<String, String> partial = new HashMap<>();
    private final long start;
    private long nodes;
    private Proposal best;

    RepairSolver(Scenario scenario, SearchLimits limits, LongSupplier clock) {
        this.scenario = scenario;
        this.limits = limits;
        this.clock = clock;
        this.start = clock.getAsLong();
    }

    RepairResult solve() {
        Optional<String> contradiction = prepareDomains();
        if (contradiction.isPresent()) {
            return result(Status.INFEASIBLE, contradiction);
        }
        boolean complete = explore(0);
        Status status;
        if (best == null) {
            status = complete ? Status.INFEASIBLE : Status.UNFINISHED;
        } else {
            status = complete ? Status.OPTIMAL : Status.FEASIBLE_UNPROVEN;
        }
        return result(status, Optional.empty());
    }

    private RepairResult result(Status status, Optional<String> reason) {
        return new RepairResult(status, Optional.ofNullable(best), reason, nodes, clock.getAsLong() - start);
    }

    private Optional<String> prepareDomains() {
        List<ShiftSlot> slots = scenario.roster().slots().stream().sorted(Comparator.comparing(ShiftSlot::id)).toList();
        // Report a lock/cancellation conflict even if another slot also has no candidate.
        for (ShiftSlot slot : slots) {
            String original = scenario.roster().originalAssignment().get(slot.id());
            if (scenario.lockedSlotIds().contains(slot.id()) && scenario.isCancelled(original)) {
                return Optional.of(slot.role() + " is locked to " + scenario.roster().volunteer(original).displayName()
                        + ", who cancelled.");
            }
        }
        for (ShiftSlot slot : slots) {
            String original = scenario.roster().originalAssignment().get(slot.id());
            boolean locked = scenario.lockedSlotIds().contains(slot.id());
            List<String> eligible = new ArrayList<>();
            // Roster supplies volunteers in ID order. Prefer the original occupant where possible.
            for (Volunteer volunteer : scenario.roster().volunteers()) {
                if (!scenario.isCancelled(volunteer.id()) && (!locked || original.equals(volunteer.id()))
                        && volunteer.availableSlotIds().contains(slot.id())
                        && volunteer.skills().containsAll(slot.requiredSkills())) {
                    if (original.equals(volunteer.id())) {
                        eligible.addFirst(original);
                    } else {
                        eligible.add(volunteer.id());
                    }
                }
            }
            if (eligible.isEmpty()) {
                return Optional.of("No eligible volunteer can cover " + slot.role() + ".");
            }
            domains.put(slot, eligible);
        }
        return Optional.empty();
    }

    /** False propagates precisely when some work could not be completed within the limits. */
    private boolean explore(int cost) {
        if (nodes >= limits.maxNodes() || expired()) {
            return false;
        }
        nodes++;
        if (best != null && cost >= best.changedSlots()) {
            return true;
        }
        if (partial.size() == domains.size()) {
            best = new Proposal(partial, cost);
            return true;
        }

        ShiftSlot chosen = null;
        List<String> candidates = List.of();
        for (var entry : domains.entrySet()) {
            ShiftSlot slot = entry.getKey();
            if (partial.containsKey(slot.id())) {
                continue;
            }
            if (expired()) {
                return false;
            }
            List<String> legal = entry.getValue().stream().filter(id -> fits(slot, id)).toList();
            if (legal.isEmpty()) {
                return true;
            }
            if (chosen == null || legal.size() < candidates.size()) {
                chosen = slot;
                candidates = legal;
            }
        }

        String slotId = chosen.id();
        String original = scenario.roster().originalAssignment().get(slotId);
        for (String candidate : candidates) {
            int nextCost = cost + (candidate.equals(original) ? 0 : 1);
            if (best != null && nextCost >= best.changedSlots()) {
                continue;
            }
            partial.put(slotId, candidate);
            boolean complete = explore(nextCost);
            partial.remove(slotId);
            if (!complete) {
                return false;
            }
            if (best != null && best.changedSlots() == 0) {
                return true;
            }
        }
        return true;
    }

    private boolean fits(ShiftSlot slot, String volunteerId) {
        for (var entry : partial.entrySet()) {
            if (volunteerId.equals(entry.getValue()) && slot.overlaps(scenario.roster().slot(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    private boolean expired() {
        return clock.getAsLong() - start >= limits.maxNanos();
    }
}
