package com.shiftrescue.event;

import com.shiftrescue.repair.RepairResult.Proposal;
import com.shiftrescue.repair.RepairResult.Status;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Server-side data for exactly the repair the coordinator reviewed. */
public record RepairDraft(UUID id, UUID eventId, long version, Set<String> cancellations,
                          Set<String> lockedSlots, Status outcome, Proposal proposal) {
    public RepairDraft {
        Objects.requireNonNull(id);
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(proposal);
        cancellations = Set.copyOf(cancellations);
        lockedSlots = Set.copyOf(lockedSlots);
        if (version < 1 || (outcome != Status.OPTIMAL && outcome != Status.FEASIBLE_UNPROVEN)) {
            throw new IllegalArgumentException("A repair draft requires a version and a feasible search result.");
        }
    }
}
