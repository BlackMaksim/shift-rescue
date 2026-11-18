package com.shiftrescue.web;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.Scenario;
import org.springframework.util.MultiValueMap;

record ScenarioForm(String action, Scenario scenario, String slotId, String candidateId) {
    private static final Set<String> FIELDS = Set.of("action", "cancelledVolunteerId", "lockedSlotIds",
            "vacantSlotId", "candidateVolunteerId");

    static ScenarioForm parse(Roster roster, MultiValueMap<String, String> fields, Set<String> confirmedCancellations) {
        if (!FIELDS.containsAll(fields.keySet())) {
            throw new InvalidForm("Unknown form field.");
        }
        for (var values : fields.values()) {
            if (values.size() > 100 || values.stream().anyMatch(value -> value.length() > 64)) {
                throw new InvalidForm("The submitted selection is too large.");
            }
        }
        String action = scalar(fields, "action");
        if (!Set.of("update", "try", "repair").contains(action)) {
            throw new InvalidForm("Choose a scenario action.");
        }
        List<String> cancelled = fields.getOrDefault("cancelledVolunteerId", List.of());
        Set<String> cancellations = new HashSet<>();
        if (!cancelled.equals(List.of(""))) {
            for (String id : cancelled) {
                if (id.isEmpty() || roster.volunteer(id) == null || !cancellations.add(id)) {
                    throw new InvalidForm("Choose each cancelled volunteer once from the roster.");
                }
            }
        }
        Set<String> locks = new HashSet<>();
        for (String id : fields.getOrDefault("lockedSlotIds", List.of())) {
            if (roster.slot(id) == null || !locks.add(id)) {
                throw new InvalidForm("Choose each locked slot once from the roster.");
            }
        }
        cancellations.addAll(confirmedCancellations);
        Scenario scenario = new Scenario(roster, cancellations, locks);
        if (!action.equals("try")) {
            return new ScenarioForm(action, scenario, "", "");
        }
        String slot = scalar(fields, "vacantSlotId");
        String candidate = scalar(fields, "candidateVolunteerId");
        if (roster.slot(slot) == null || scenario.currentAssignment().containsKey(slot)) {
            throw new InvalidForm("Update the scenario and choose a currently vacant slot.", scenario);
        }
        if (roster.volunteer(candidate) == null) {
            throw new InvalidForm("Choose a replacement volunteer from the roster.", scenario);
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
        private final Scenario scenario;

        InvalidForm(String message) {
            this(message, null);
        }

        InvalidForm(String message, Scenario scenario) {
            super(message);
            this.scenario = scenario;
        }

        Scenario scenario() {
            return scenario;
        }
    }
}
