package com.shiftrescue.web;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.Scenario;
import org.springframework.util.MultiValueMap;

record ScenarioForm(String action, Scenario scenario, String slotId, String candidateId) {
    private static final Set<String> FIELDS = Set.of("action", "cancelledVolunteerId", "lockedSlotIds",
            "vacantSlotId", "candidateVolunteerId");

    static ScenarioForm parse(Roster roster, MultiValueMap<String, String> fields) {
        if (!FIELDS.containsAll(fields.keySet())) {
            throw new InvalidForm("Unknown form field.");
        }
        for (var values : fields.values()) {
            if (values.size() > 32 || values.stream().anyMatch(value -> value.length() > 64)) {
                throw new InvalidForm("The submitted selection is too large.");
            }
        }
        String action = scalar(fields, "action");
        if (!Set.of("update", "try", "repair").contains(action)) {
            throw new InvalidForm("Choose a scenario action.");
        }
        String cancelled = scalar(fields, "cancelledVolunteerId");
        if (!cancelled.isEmpty() && roster.volunteer(cancelled) == null) {
            throw new InvalidForm("Choose a volunteer from the roster.");
        }
        Set<String> locks = new HashSet<>();
        for (String id : fields.getOrDefault("lockedSlotIds", List.of())) {
            if (roster.slot(id) == null || !locks.add(id)) {
                throw new InvalidForm("Choose each locked slot once from the roster.");
            }
        }
        Scenario scenario = new Scenario(roster, Optional.of(cancelled).filter(id -> !id.isEmpty()), locks);
        if (!action.equals("try")) {
            return new ScenarioForm(action, scenario, "", "");
        }
        String slot = scalar(fields, "vacantSlotId");
        String candidate = scalar(fields, "candidateVolunteerId");
        if (roster.slot(slot) == null || scenario.currentAssignment().containsKey(slot)) {
            throw new InvalidForm("Update the scenario and choose a currently vacant slot.");
        }
        if (roster.volunteer(candidate) == null) {
            throw new InvalidForm("Choose a replacement volunteer from the roster.");
        }
        return new ScenarioForm(action, scenario, slot, candidate);
    }

    private static String scalar(MultiValueMap<String, String> fields, String name) {
        var values = fields.getOrDefault(name, List.of());
        if (values.stream().distinct().count() > 1) {
            throw new InvalidForm("Submit a single selection for each control.");
        }
        return values.isEmpty() ? "" : values.getFirst();
    }

    static final class InvalidForm extends RuntimeException {
        InvalidForm(String message) {
            super(message);
        }
    }
}
