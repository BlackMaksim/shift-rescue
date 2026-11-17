package com.shiftrescue.domain;

import java.time.LocalTime;
import java.util.Objects;
import java.util.Set;

public record ShiftSlot(String id, String role, LocalTime start, LocalTime end, Set<String> requiredSkills) {

    public ShiftSlot {
        DomainInput.requireText(id, "Slot ID");
        DomainInput.requireText(role, "Slot role");
        Objects.requireNonNull(start, "Slot start");
        Objects.requireNonNull(end, "Slot end");
        if (start.getSecond() != 0 || start.getNano() != 0 || end.getSecond() != 0 || end.getNano() != 0) {
            throw new IllegalArgumentException("Slot times must use whole minutes.");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Slot end must be after its start on the same day.");
        }
        requiredSkills = DomainInput.copyIds(requiredSkills, "Required skill ID");
    }

    public boolean overlaps(ShiftSlot other) {
        return start.isBefore(other.end()) && other.start().isBefore(end);
    }
}
