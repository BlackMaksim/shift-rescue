package com.shiftrescue.repair;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public record RepairResult(Status status, Optional<Proposal> proposal, Optional<String> reason,
                           long visitedNodes, long elapsedNanos) {
    public enum Status { OPTIMAL, FEASIBLE_UNPROVEN, INFEASIBLE, UNFINISHED }

    public record Proposal(Map<String, String> assignment, int changedSlots) {
        public Proposal {
            assignment = Map.copyOf(assignment);
            if (changedSlots < 0 || changedSlots > assignment.size()) {
                throw new IllegalArgumentException("Invalid number of changed slots.");
            }
        }
    }

    public RepairResult {
        Objects.requireNonNull(status);
        Objects.requireNonNull(proposal);
        Objects.requireNonNull(reason);
        boolean hasSolution = status == Status.OPTIMAL || status == Status.FEASIBLE_UNPROVEN;
        if (hasSolution != proposal.isPresent() || visitedNodes < 0 || elapsedNanos < 0) {
            throw new IllegalArgumentException("Inconsistent repair result.");
        }
        if (reason.isPresent() && status != Status.INFEASIBLE) {
            throw new IllegalArgumentException("A contradiction reason requires an infeasible result.");
        }
    }
}
