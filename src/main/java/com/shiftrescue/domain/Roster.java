package com.shiftrescue.domain;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Roster {

    private static final Comparator<ShiftSlot> SLOT_ORDER = Comparator.comparing(ShiftSlot::start)
            .thenComparing(ShiftSlot::end)
            .thenComparing(ShiftSlot::id);

    private final List<ShiftSlot> slots;
    private final List<Volunteer> volunteers;
    private final Map<String, ShiftSlot> slotsById;
    private final Map<String, Volunteer> volunteersById;
    private final Map<String, String> originalAssignment;

    public Roster(List<ShiftSlot> slots, List<Volunteer> volunteers, Map<String, String> originalAssignment) {
        this.slots = List.copyOf(slots).stream().sorted(SLOT_ORDER).toList();
        this.volunteers = List.copyOf(volunteers).stream().sorted(Comparator.comparing(Volunteer::id)).toList();

        Map<String, ShiftSlot> slotIndex = new HashMap<>();
        for (ShiftSlot slot : this.slots) {
            if (slotIndex.putIfAbsent(slot.id(), slot) != null) {
                throw new IllegalArgumentException("Duplicate slot ID: " + slot.id());
            }
        }
        slotsById = Map.copyOf(slotIndex);

        Map<String, Volunteer> volunteerIndex = new HashMap<>();
        for (Volunteer volunteer : this.volunteers) {
            if (volunteerIndex.putIfAbsent(volunteer.id(), volunteer) != null) {
                throw new IllegalArgumentException("Duplicate volunteer ID: " + volunteer.id());
            }
            for (String slotId : volunteer.availableSlotIds().stream().sorted().toList()) {
                if (!slotIndex.containsKey(slotId)) {
                    throw new IllegalArgumentException(volunteer.displayName() + " has an unknown availability slot: " + slotId);
                }
            }
        }
        volunteersById = Map.copyOf(volunteerIndex);

        Map<String, String> supplied = Map.copyOf(originalAssignment);
        if (!supplied.keySet().equals(slotsById.keySet())) {
            throw new IllegalArgumentException("The original assignment must cover exactly the known slots.");
        }
        Map<String, String> orderedAssignment = new LinkedHashMap<>();
        for (ShiftSlot slot : this.slots) {
            orderedAssignment.put(slot.id(), supplied.get(slot.id()));
        }
        this.originalAssignment = Collections.unmodifiableMap(orderedAssignment);
        Scenario baseline = new Scenario(this, Set.of(), Set.of());
        List<Violation> violations = AssignmentValidator.validateComplete(baseline, this.originalAssignment);
        if (!violations.isEmpty()) {
            throw new InvalidOriginalAssignment(violations.getFirst());
        }
    }

    public static final class InvalidOriginalAssignment extends IllegalArgumentException {
        private final Violation violation;

        private InvalidOriginalAssignment(Violation violation) {
            super("Invalid original assignment. " + violation.message());
            this.violation = violation;
        }

        public Violation violation() {
            return violation;
        }
    }

    public List<ShiftSlot> slots() {
        return slots;
    }

    public List<Volunteer> volunteers() {
        return volunteers;
    }

    public ShiftSlot slot(String id) {
        return slotsById.get(id);
    }

    public Volunteer volunteer(String id) {
        return volunteersById.get(id);
    }

    public Map<String, String> originalAssignment() {
        return originalAssignment;
    }
}
