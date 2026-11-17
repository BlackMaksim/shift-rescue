package com.shiftrescue.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public record Scenario(Roster roster, Optional<String> cancelledVolunteerId, Set<String> lockedSlotIds) {

    public Scenario {
        Objects.requireNonNull(roster, "Roster");
        Objects.requireNonNull(cancelledVolunteerId, "Cancelled volunteer selection");
        if (cancelledVolunteerId.isPresent() && roster.volunteer(cancelledVolunteerId.get()) == null) {
            throw new IllegalArgumentException("Unknown cancelled volunteer: " + cancelledVolunteerId.get());
        }
        lockedSlotIds = DomainInput.copyIds(lockedSlotIds, "Locked slot ID");
        for (String slotId : lockedSlotIds.stream().sorted().toList()) {
            if (roster.slot(slotId) == null) {
                throw new IllegalArgumentException("Unknown locked slot: " + slotId);
            }
        }
    }

    public boolean isCancelled(String volunteerId) {
        return cancelledVolunteerId.isPresent() && cancelledVolunteerId.get().equals(volunteerId);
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
