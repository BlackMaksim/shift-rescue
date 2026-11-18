package com.shiftrescue.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record Scenario(Roster roster, Set<String> cancelledVolunteerIds, Set<String> lockedSlotIds) {

    public Scenario {
        Objects.requireNonNull(roster, "Roster");
        cancelledVolunteerIds = DomainInput.copyIds(cancelledVolunteerIds, "Cancelled volunteer ID");
        for (String id : cancelledVolunteerIds.stream().sorted().toList()) {
            if (roster.volunteer(id) == null) {
                throw new IllegalArgumentException("Unknown cancelled volunteer: " + id);
            }
        }
        lockedSlotIds = DomainInput.copyIds(lockedSlotIds, "Locked slot ID");
        for (String slotId : lockedSlotIds.stream().sorted().toList()) {
            if (roster.slot(slotId) == null) {
                throw new IllegalArgumentException("Unknown locked slot: " + slotId);
            }
        }
    }

    public boolean isCancelled(String volunteerId) {
        return cancelledVolunteerIds.contains(volunteerId);
    }

    public Map<String, String> currentAssignment() {
        Map<String, String> current = new LinkedHashMap<>();
        roster.originalAssignment().forEach((slotId, volunteerId) -> {
            if (!isCancelled(volunteerId)) {
                current.put(slotId, volunteerId);
            }
        });
        return Collections.unmodifiableMap(current);
    }
}
