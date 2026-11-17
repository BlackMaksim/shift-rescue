package com.shiftrescue.domain;

import java.util.Objects;

/** An assignment diagnostic. Missing assignments have no volunteer ID, and only overlaps have a conflicting slot. */
public record Violation(Code code, String slotId, String volunteerId, String conflictingSlotId, String message) {

    public enum Code {
        UNKNOWN_SLOT,
        MISSING_ASSIGNMENT,
        UNKNOWN_VOLUNTEER,
        CANCELLED_VOLUNTEER,
        SLOT_ALREADY_FILLED,
        LOCKED_SLOT_CHANGED,
        MISSING_SKILLS,
        UNAVAILABLE,
        OVERLAP
    }

    public Violation {
        Objects.requireNonNull(code, "Violation code");
        Objects.requireNonNull(slotId, "Slot ID");
        DomainInput.requireText(message, "Violation message");
    }

    Violation(Code code, String slotId, String volunteerId, String message) {
        this(code, slotId, volunteerId, null, message);
    }
}
