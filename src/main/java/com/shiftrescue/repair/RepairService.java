package com.shiftrescue.repair;

import com.shiftrescue.domain.AssignmentValidator;
import com.shiftrescue.domain.Scenario;

import java.util.Objects;
import java.util.function.BiFunction;

public final class RepairService {
    private static final System.Logger LOG = System.getLogger(RepairService.class.getName());
    private final BiFunction<Scenario, SearchLimits, RepairResult> search;

    public RepairService() {
        this((scenario, limits) -> new RepairSolver(scenario, limits, System::nanoTime).solve());
    }

    RepairService(BiFunction<Scenario, SearchLimits, RepairResult> search) {
        this.search = search;
    }

    public RepairResult repair(Scenario scenario) {
        return repair(scenario, SearchLimits.DEFAULT);
    }

    public RepairResult repair(Scenario scenario, SearchLimits limits) {
        Objects.requireNonNull(scenario);
        Objects.requireNonNull(limits);
        RepairResult result = search.apply(scenario, limits);
        result.proposal().ifPresent(proposal -> {
            var violations = AssignmentValidator.validateComplete(scenario, proposal.assignment());
            if (!violations.isEmpty() || AssignmentValidator.countChangedSlots(
                    scenario.roster(), proposal.assignment()) != proposal.changedSlots()) {
                LOG.log(System.Logger.Level.ERROR, "Repair verification failed for {0}; violations: {1}",
                        result.status(), violations.stream().map(v -> v.code()).toList());
                throw new IllegalStateException("The proposed repair failed verification.");
            }
        });
        return result;
    }
}
