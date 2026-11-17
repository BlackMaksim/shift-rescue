package com.shiftrescue.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.shiftrescue.domain.Violation.Code;

public final class AssignmentValidator {

    private AssignmentValidator() {
    }

    public static List<Violation> validateComplete(Scenario scenario, Map<String, String> proposedAssignment) {
        Roster roster = scenario.roster();
        Map<String, String> proposal = Map.copyOf(proposedAssignment);
        List<Violation> violations = new ArrayList<>();

        for (String slotId : proposal.keySet().stream().sorted().toList()) {
            if (roster.slot(slotId) == null) {
                violations.add(unknownSlot(slotId, proposal.get(slotId)));
            }
        }

        Map<String, List<ShiftSlot>> earlierSlotsByVolunteer = new HashMap<>();
        for (ShiftSlot slot : roster.slots()) {
            String volunteerId = proposal.get(slot.id());
            if (volunteerId == null) {
                violations.add(new Violation(Code.MISSING_ASSIGNMENT, slot.id(), null,
                        slot.role() + " needs an assignment."));
                continue;
            }

            Volunteer volunteer = roster.volunteer(volunteerId);
            if (volunteer == null) {
                violations.add(unknownVolunteer(slot, volunteerId));
                continue;
            }

            addCancellationViolation(violations, scenario, slot, volunteer);
            String originalId = roster.originalAssignment().get(slot.id());
            if (scenario.lockedSlotIds().contains(slot.id()) && !volunteerId.equals(originalId)) {
                Volunteer original = roster.volunteer(originalId);
                violations.add(new Violation(Code.LOCKED_SLOT_CHANGED, slot.id(), volunteerId,
                        slot.role() + " is locked to " + original.displayName() + "."));
            }
            addEligibilityViolations(violations, slot, volunteer);

            List<ShiftSlot> earlierSlots = earlierSlotsByVolunteer.computeIfAbsent(volunteerId, id -> new ArrayList<>());
            for (ShiftSlot earlier : earlierSlots) {
                addOverlapViolation(violations, slot, volunteer, earlier);
            }
            earlierSlots.add(slot);
        }
        return List.copyOf(violations);
    }

    public static List<Violation> validateDirectReplacement(Scenario scenario, String slotId, String candidateId) {
        Objects.requireNonNull(slotId, "Slot ID");
        Objects.requireNonNull(candidateId, "Candidate ID");
        Roster roster = scenario.roster();
        ShiftSlot slot = roster.slot(slotId);
        if (slot == null) {
            return List.of(unknownSlot(slotId, candidateId));
        }
        Volunteer candidate = roster.volunteer(candidateId);
        if (candidate == null) {
            return List.of(unknownVolunteer(slot, candidateId));
        }

        Map<String, String> current = scenario.currentAssignment();
        if (current.containsKey(slotId)) {
            return List.of(new Violation(Code.SLOT_ALREADY_FILLED, slotId, candidateId,
                    slot.role() + " already has an assignment. Choose a vacant slot."));
        }
        if (scenario.lockedSlotIds().contains(slotId)) {
            Volunteer original = roster.volunteer(roster.originalAssignment().get(slotId));
            return List.of(new Violation(Code.LOCKED_SLOT_CHANGED, slotId, candidateId,
                    slot.role() + " is locked to " + original.displayName() + ", who cancelled."));
        }

        List<Violation> violations = new ArrayList<>();
        addCancellationViolation(violations, scenario, slot, candidate);
        addEligibilityViolations(violations, slot, candidate);
        for (ShiftSlot existingSlot : roster.slots()) {
            if (candidateId.equals(current.get(existingSlot.id()))) {
                addOverlapViolation(violations, slot, candidate, existingSlot);
            }
        }
        return List.copyOf(violations);
    }

    /** Counts changes against the original roster after the caller has verified the complete proposal. */
    public static int countChangedSlots(Roster roster, Map<String, String> proposedAssignment) {
        Map<String, String> proposal = Map.copyOf(proposedAssignment);
        if (!proposal.keySet().equals(roster.originalAssignment().keySet())) {
            throw new IllegalArgumentException("Disruption requires an assignment for exactly the known slots.");
        }
        int changedSlots = 0;
        for (ShiftSlot slot : roster.slots()) {
            if (!roster.originalAssignment().get(slot.id()).equals(proposal.get(slot.id()))) {
                changedSlots++;
            }
        }
        return changedSlots;
    }

    private static Violation unknownSlot(String slotId, String volunteerId) {
        return new Violation(Code.UNKNOWN_SLOT, slotId, volunteerId, "The selected slot is not part of this roster.");
    }

    private static Violation unknownVolunteer(ShiftSlot slot, String volunteerId) {
        return new Violation(Code.UNKNOWN_VOLUNTEER, slot.id(), volunteerId,
                slot.role() + " references a volunteer who is not on this roster.");
    }

    private static void addCancellationViolation(
            List<Violation> violations, Scenario scenario, ShiftSlot slot, Volunteer volunteer) {
        if (scenario.isCancelled(volunteer.id())) {
            violations.add(new Violation(Code.CANCELLED_VOLUNTEER, slot.id(), volunteer.id(),
                    volunteer.displayName() + " cancelled and cannot cover " + slot.role() + "."));
        }
    }

    private static void addEligibilityViolations(List<Violation> violations, ShiftSlot slot, Volunteer volunteer) {
        if (!volunteer.availableSlotIds().contains(slot.id())) {
            violations.add(new Violation(Code.UNAVAILABLE, slot.id(), volunteer.id(),
                    volunteer.displayName() + " is unavailable for " + slot.role() + "."));
        }
        if (!volunteer.skills().containsAll(slot.requiredSkills())) {
            List<String> missing = slot.requiredSkills().stream()
                    .filter(skill -> !volunteer.skills().contains(skill))
                    .sorted()
                    .toList();
            violations.add(new Violation(Code.MISSING_SKILLS, slot.id(), volunteer.id(),
                    volunteer.displayName() + " lacks required skills for " + slot.role()
                            + " (" + String.join(", ", missing) + ")."));
        }
    }

    private static void addOverlapViolation(
            List<Violation> violations, ShiftSlot slot, Volunteer volunteer, ShiftSlot otherSlot) {
        if (slot.overlaps(otherSlot)) {
            violations.add(new Violation(Code.OVERLAP, slot.id(), volunteer.id(), otherSlot.id(),
                    volunteer.displayName() + " cannot cover " + slot.role() + " because it overlaps "
                            + otherSlot.role() + "."));
        }
    }
}
