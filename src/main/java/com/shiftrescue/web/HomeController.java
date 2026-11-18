package com.shiftrescue.web;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.shiftrescue.demo.DemoRosterFactory;
import com.shiftrescue.domain.AssignmentValidator;
import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.Scenario;
import com.shiftrescue.domain.Violation;
import com.shiftrescue.event.EventRosterStore;
import com.shiftrescue.repair.RepairService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
class HomeController {
    private static final System.Logger LOG = System.getLogger(HomeController.class.getName());
    private final Page demo = new Page(DemoRosterFactory.EVENT_NAME, "", "/", "/scenario", DemoRosterFactory.create());
    private final RepairService repairs;
    private final Optional<EventRosterStore> events;

    HomeController(RepairService repairs, Optional<EventRosterStore> events) {
        this.repairs = repairs;
        this.events = events;
    }

    @Bean
    static RepairService repairService() {
        return new RepairService();
    }

    @GetMapping({"/", "/events/{eventId}"})
    String home(@PathVariable(name = "eventId", required = false) UUID eventId, Model model) {
        Page page = page(eventId);
        populate(model, page, new Scenario(page.roster(), Set.of(), Set.of()));
        return "index";
    }

    @GetMapping("/events")
    String events(Model model) {
        var repository = events.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("events", repository.recent());
        return "saved-events";
    }

    @PostMapping({"/scenario", "/events/{eventId}/scenario"})
    String scenario(@PathVariable(name = "eventId", required = false) UUID eventId,
                    @RequestParam MultiValueMap<String, String> fields, Model model, HttpServletResponse response) {
        Page page = page(eventId);
        Roster roster = page.roster();
        ScenarioForm form;
        try {
            form = ScenarioForm.parse(roster, fields);
        } catch (ScenarioForm.InvalidForm invalid) {
            response.setStatus(400);
            model.addAttribute("errorMessage", invalid.getMessage());
            var scenario = invalid.scenario() == null ? new Scenario(roster, Set.of(), Set.of()) : invalid.scenario();
            populate(model, page, scenario);
            return "index";
        }
        populate(model, page, form.scenario());
        if (form.action().equals("try")) {
            List<Violation> violations = AssignmentValidator.validateDirectReplacement(form.scenario(), form.slotId(), form.candidateId());
            model.addAttribute("selectedSlot", form.slotId());
            model.addAttribute("selectedCandidate", form.candidateId());
            model.addAttribute("feedback", violations.isEmpty()
                    ? List.of(roster.volunteer(form.candidateId()).displayName() + " can cover "
                            + roster.slot(form.slotId()).role() + " directly.")
                    : violations.stream().map(Violation::message).toList());
        }
        if (form.action().equals("repair")) {
            try {
                var result = repairs.repair(form.scenario());
                model.addAttribute("outcome", result.status().name());
                model.addAttribute("reason", result.reason().orElse(null));
                result.proposal().ifPresent(proposal -> model.addAttribute("proposal", proposal));
            } catch (RuntimeException failure) {
                LOG.log(System.Logger.Level.ERROR, "Could not produce a verified repair.", failure);
                response.setStatus(500);
                model.addAttribute("errorMessage", eventId == null
                        ? "The repair could not be verified. Try again or reset the demo."
                        : "The repair could not be verified. Try again or reset the scenario.");
            }
        }
        return "index";
    }

    private Page page(UUID eventId) {
        if (eventId == null) {
            return demo;
        }
        var saved = events.flatMap(store -> store.find(eventId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var event = saved.summary();
        String url = "/events/" + event.id();
        String description = event.date() + " · " + event.zone() + " (" + event.offset() + ") · Version " + event.version();
        return new Page(event.name(), description, url, url + "/scenario", saved.roster());
    }

    private void populate(Model model, Page page, Scenario scenario) {
        Roster roster = page.roster();
        var current = scenario.currentAssignment();
        model.addAttribute("event", page.name());
        model.addAttribute("eventDetails", page.details());
        model.addAttribute("resetPath", page.resetPath());
        model.addAttribute("scenarioAction", page.scenarioAction());
        model.addAttribute("canSave", events.isPresent());
        model.addAttribute("roster", roster);
        model.addAttribute("cancelledIds", scenario.cancelledVolunteerIds());
        model.addAttribute("cancelledNames", roster.volunteers().stream()
                .filter(volunteer -> scenario.isCancelled(volunteer.id()))
                .map(volunteer -> volunteer.displayName())
                .toList());
        model.addAttribute("locks", scenario.lockedSlotIds());
        model.addAttribute("current", current);
        model.addAttribute("vacancies", roster.slots().stream().filter(slot -> !current.containsKey(slot.id())).toList());
    }

    private record Page(String name, String details, String resetPath, String scenarioAction, Roster roster) {}
}
