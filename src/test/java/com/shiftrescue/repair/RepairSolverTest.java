package com.shiftrescue.repair;

import com.shiftrescue.demo.DemoRosterFactory;
import com.shiftrescue.domain.AssignmentValidator;
import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.Scenario;
import com.shiftrescue.domain.ShiftSlot;
import com.shiftrescue.domain.Volunteer;
import com.shiftrescue.repair.RepairResult.Proposal;
import com.shiftrescue.repair.RepairResult.Status;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.*;

class RepairSolverTest {
    private final Roster demo = DemoRosterFactory.create();
    private final RepairService service = new RepairService();
    private static final SearchLimits GENEROUS = new SearchLimits(50_000, Long.MAX_VALUE);

    @Test
    void provesDemoChainAndKeepsUnaffectedAssignments() {
        Scenario alex = new Scenario(demo, Set.of("alex"), Set.of());
        RepairResult result = service.repair(alex, GENEROUS);
        assertThat(result.status()).isEqualTo(Status.OPTIMAL);
        assertThat(result.proposal().orElseThrow()).isEqualTo(new Proposal(Map.of(
                "desk", "bea", "registration", "chen", "av", "dev",
                "setup", "eli", "floor", "farah", "teardown", "gio"), 3));
        System.out.printf("Alex demo: %s, %d visited nodes, %d ns%n",
                result.status(), result.visitedNodes(), result.elapsedNanos());
    }

    @Test
    void repeatedRequestsKeepOriginalAndFarahScenariosIndependent() {
        Scenario original = new Scenario(demo, Set.of(), Set.of());
        Scenario farah = new Scenario(demo, Set.of("farah"), Set.of());
        var initial = service.repair(original, GENEROUS);
        assertThat(initial.status()).isEqualTo(Status.OPTIMAL);
        assertThat(initial.proposal().orElseThrow()).isEqualTo(new Proposal(demo.originalAssignment(), 0));
        var repaired = service.repair(farah, GENEROUS);
        assertThat(repaired.status()).isEqualTo(Status.OPTIMAL);
        assertThat(repaired.proposal().orElseThrow().changedSlots()).isOne();
        assertThat(repaired.proposal().orElseThrow().assignment()).containsEntry("floor", "hana");
        assertThat(service.repair(original, GENEROUS).proposal()).isEqualTo(initial.proposal());
    }

    @Test
    void distinguishesStaticContradictionsFromAnInterruptedAndACompletedSearch() {
        SearchLimits zero = new SearchLimits(0, 0);
        var lockedVacancy = service.repair(new Scenario(demo, Set.of("alex"), Set.of("desk")), zero);
        assertThat(lockedVacancy.status()).isEqualTo(Status.INFEASIBLE);
        assertThat(lockedVacancy.reason().orElseThrow()).contains("Help desk", "Alex", "locked");
        assertThat(lockedVacancy.visitedNodes()).isZero();
        var noCandidate = service.repair(new Scenario(demo, Set.of("eli"), Set.of()), zero);
        assertThat(noCandidate.status()).isEqualTo(Status.INFEASIBLE);
        assertThat(noCandidate.reason().orElseThrow()).contains("Setup");

        Scenario lockedChain = new Scenario(demo, Set.of("alex"), Set.of("registration"));
        assertThat(service.repair(lockedChain, zero).status()).isEqualTo(Status.UNFINISHED);
        var proved = service.repair(lockedChain, GENEROUS);
        assertThat(proved.status()).isEqualTo(Status.INFEASIBLE);
        assertThat(proved.proposal()).isEmpty();
    }

    @Test
    void cannotAssignOneVolunteerToTwoOverlappingVacancies() {
        var start = LocalTime.of(9, 0);
        var end = LocalTime.of(10, 0);
        var slots = List.of(new ShiftSlot("a", "A", start, end, Set.of()),
                new ShiftSlot("b", "B", start, end, Set.of()));
        var volunteers = List.of(new Volunteer("x", "X", Set.of(), Set.of("a")),
                new Volunteer("y", "Y", Set.of(), Set.of("b")),
                new Volunteer("z", "Z", Set.of(), Set.of("a", "b")));
        var roster = new Roster(slots, volunteers, Map.of("a", "x", "b", "y"));
        var scenario = new Scenario(roster, Set.of("x", "y"), Set.of());

        assertThat(scenario.currentAssignment()).isEmpty();
        var result = service.repair(scenario, GENEROUS);
        assertThat(result.status()).isEqualTo(Status.INFEASIBLE);
        assertThat(result.proposal()).isEmpty();
    }

    private static Scenario twoSlots(Set<String> spareAvailability) {
        var start = LocalTime.of(9, 0);
        var end = LocalTime.of(10, 0);
        var slots = List.of(new ShiftSlot("a", "A", start, end, Set.of()),
                new ShiftSlot("b", "B", start, end, Set.of()));
        var people = List.of(new Volunteer("x", "X", Set.of(), Set.of("a")),
                new Volunteer("y", "Y", Set.of(), Set.of("a", "b")),
                new Volunteer("w", "W", Set.of(), Set.of("b")),
                new Volunteer("z", "Z", Set.of(), spareAvailability));
        return new Scenario(new Roster(slots, people, Map.of("a", "x", "b", "y")), Set.of("x"), Set.of());
    }

    private static RepairResult bounded(Scenario scenario, long nodes) {
        return new RepairSolver(scenario, new SearchLimits(nodes, Long.MAX_VALUE), () -> 0L).solve();
    }

    @Test
    void interruptionCanHideACheaperRepair() {
        Scenario scenario = twoSlots(Set.of("a"));
        var empty = bounded(scenario, 0);
        assertThat(empty.status()).isEqualTo(Status.UNFINISHED);
        assertThat(empty.proposal()).isEmpty();
        var partialSearch = bounded(scenario, 3);
        assertThat(partialSearch.status()).isEqualTo(Status.FEASIBLE_UNPROVEN);
        assertThat(partialSearch.visitedNodes()).isEqualTo(3);
        var candidate = partialSearch.proposal().orElseThrow();
        assertThat(candidate).isEqualTo(new Proposal(Map.of("a", "y", "b", "w"), 2));
        assertThat(AssignmentValidator.validateComplete(scenario, candidate.assignment())).isEmpty();

        var complete = bounded(scenario, 5);
        assertThat(complete.visitedNodes()).isEqualTo(5);
        assertThat(complete.status()).isEqualTo(Status.OPTIMAL);
        assertThat(complete.proposal().orElseThrow()).isEqualTo(new Proposal(Map.of("a", "z", "b", "y"), 1));
    }

    @Test
    void provesForcedNonDemoChainAndIsRepeatableWithTiedRepairs() {
        var forced = bounded(twoSlots(Set.of()), 3);
        assertThat(forced.status()).isEqualTo(Status.OPTIMAL);
        assertThat(forced.proposal().orElseThrow().changedSlots()).isEqualTo(2);
        var tied = twoSlots(Set.of("b"));
        var first = bounded(tied, 25);
        assertThat(first.status()).isEqualTo(Status.OPTIMAL);
        assertThat(first.proposal().orElseThrow().changedSlots()).isEqualTo(2);
        assertThat(bounded(tied, 25).proposal()).isEqualTo(first.proposal());
    }

    @Test
    void clockCanInterruptBeforeAnotherBranchWithoutSleeping() {
        var clock = new AtomicLong();
        var result = new RepairSolver(twoSlots(Set.of("a")), new SearchLimits(100, 4), clock::getAndIncrement).solve();
        assertThat(result.status()).isEqualTo(Status.UNFINISHED);
        assertThat(result.visitedNodes()).isOne();
        assertThat(result.proposal()).isEmpty();
        assertThat(result.elapsedNanos()).isGreaterThanOrEqualTo(4);
    }

    @Test
    void resultEnforcesStatusCostAndImmutableAssignment() {
        Map<String, String> mutable = new HashMap<>(Map.of("a", "x"));
        var proposal = new Proposal(mutable, 1);
        mutable.clear();
        assertThat(proposal.assignment()).containsEntry("a", "x");
        for (Status status : List.of(Status.UNFINISHED, Status.INFEASIBLE)) {
            assertThatIllegalArgumentException().isThrownBy(() ->
                    new RepairResult(status, Optional.of(proposal), Optional.empty(), 0, 0));
        }
        for (Status status : List.of(Status.OPTIMAL, Status.FEASIBLE_UNPROVEN)) {
            assertThatIllegalArgumentException().isThrownBy(() ->
                    new RepairResult(status, Optional.empty(), Optional.empty(), 0, 0));
        }
        assertThatIllegalArgumentException().isThrownBy(() -> new Proposal(Map.of(), 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new SearchLimits(-1, 0));
    }

    @Test
    void serviceSuppressesInvalidAssignmentAndWrongCost() {
        Scenario original = new Scenario(demo, Set.of(), Set.of());
        for (Proposal bad : List.of(new Proposal(Map.of(), 0), new Proposal(demo.originalAssignment(), 1))) {
            var serviceWithBadSearch = new RepairService((scenario, limits) -> new RepairResult(
                    Status.FEASIBLE_UNPROVEN, Optional.of(bad), Optional.empty(), 2, 1));
            assertThatIllegalStateException().isThrownBy(() -> serviceWithBadSearch.repair(original, GENEROUS))
                    .withMessageContaining("failed verification");
        }
    }
}
