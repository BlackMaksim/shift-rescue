package com.shiftrescue.domain;

import java.util.Set;

public record Volunteer(String id, String displayName, Set<String> skills, Set<String> availableSlotIds) {

    public Volunteer {
        DomainInput.requireText(id, "Volunteer ID");
        DomainInput.requireText(displayName, "Volunteer display name");
        skills = DomainInput.copyIds(skills, "Skill ID");
        availableSlotIds = DomainInput.copyIds(availableSlotIds, "Available slot ID");
    }
}
