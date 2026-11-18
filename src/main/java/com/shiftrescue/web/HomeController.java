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
import com.shiftrescue.event.EventCsv;
import com.shiftrescue.event.EventRosterStore;
import com.shiftrescue.event.RepairDraft;
import com.shiftrescue.repair.RepairService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class HomeController {
    private static final System.Logger LOG = System.getLogger(HomeController.class.getName());
    private static final String DRAFT_KEY = HomeController.class.getName() + ".repair";
    private final Page demo = new Page(DemoRosterFactory.EVENT_NAME, "", "/", "/scenario",
            DemoRosterFactory.create(), null, 0, Set.of());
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
        populate(model, page, new Scenario(page.roster(), page.confirmedCancellations(), Set.of()));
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
                    @RequestParam MultiValueMap<String, String> fields, Model model, HttpServletResponse response,
                    HttpServletRequest request) {
        Page page = page(eventId);
        Roster roster = page.roster();
        ScenarioForm form;
        try {
            form = ScenarioForm.parse(roster, fields, page.confirmedCancellations());
        } catch (ScenarioForm.InvalidForm invalid) {
            response.setStatus(400);
            model.addAttribute("errorMessage", invalid.getMessage());
            var scenario = invalid.scenario() == null ? new Scenario(roster, page.confirmedCancellations(), Set.of()) : invalid.scenario();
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
                result.proposal().ifPresent(proposal -> {
                    model.addAttribute("proposal", proposal);
                    if (page.eventId() != null && (proposal.changedSlots() > 0
                            || !form.scenario().cancelledVolunteerIds().equals(page.confirmedCancellations()))) {
                        var draft = new RepairDraft(UUID.randomUUID(), page.eventId(), page.version(),
                                form.scenario().cancelledVolunteerIds(), form.scenario().lockedSlotIds(),
                                result.status(), proposal);
                        request.getSession().setAttribute(DRAFT_KEY, new PendingRepair(draft, Instant.now().plusSeconds(900)));
                        model.addAttribute("repairDraftId", draft.id());
                    }
                });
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

    @PostMapping("/events/{eventId}/apply")
    String apply(@PathVariable UUID eventId, @RequestParam UUID draftId, HttpServletRequest request,
                 HttpServletResponse response, Model model, RedirectAttributes redirect) {
        var store = repository();
        var session = request.getSession(false);
        var pending = session == null ? null : (PendingRepair) session.getAttribute(DRAFT_KEY);
        if (pending == null || !pending.draft().id().equals(draftId) || !pending.draft().eventId().equals(eventId)
                || !pending.expiresAt().isAfter(Instant.now())) {
            return rejected(eventId, model, response, "This proposal expired or was replaced. Run the search again.");
        }

        try {
            if (!store.apply(pending.draft())) {
                return rejected(eventId, model, response, "The roster changed. Review the latest version and run the search again.");
            }
        } catch (EventRosterStore.RejectedRepair failure) {
            return rejected(eventId, model, response, "The proposal failed verification. Run the search again.");
        } catch (DataAccessException | org.springframework.transaction.TransactionException failure) {
            LOG.log(System.Logger.Level.ERROR, "Could not apply repair " + draftId + " ("
                    + failure.getClass().getSimpleName() + ")");
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            model.addAttribute("errorMessage", "The roster could not be saved. Run the search again.");
            return home(eventId, model);
        }

        redirect.addFlashAttribute("successMessage", "Repair applied. This is the updated roster.");
        return "redirect:/events/" + eventId;
    }

    @GetMapping("/events/{eventId}/history")
    String history(@PathVariable UUID eventId, Model model) {
        model.addAttribute("event", saved(eventId).summary());
        model.addAttribute("history", repository().history(eventId));
        return "event-history";
    }

    @GetMapping("/events/{eventId}/export")
    ResponseEntity<String> export(@PathVariable UUID eventId) {
        var event = saved(eventId);
        String filename = "roster-" + eventId + "-v" + event.summary().version() + ".csv";
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(EventCsv.export(event));
    }

    private String rejected(UUID eventId, Model model, HttpServletResponse response, String message) {
        response.setStatus(HttpServletResponse.SC_CONFLICT);
        model.addAttribute("errorMessage", message);
        return home(eventId, model);
    }

    private EventRosterStore repository() {
        return events.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private EventRosterStore.SavedEvent saved(UUID eventId) {
        return repository().find(eventId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Page page(UUID eventId) {
        if (eventId == null) {
            return demo;
        }
        var saved = saved(eventId);
        var event = saved.summary();
        String url = "/events/" + event.id();
        String description = event.date() + " · " + event.zone() + " (" + event.offset() + ") · Version " + event.version();
        return new Page(event.name(), description, url, url + "/scenario", saved.roster(), event.id(), event.version(), saved.cancellations());
    }

    private void populate(Model model, Page page, Scenario scenario) {
        Roster roster = page.roster();
        var current = scenario.currentAssignment();
        model.addAttribute("event", page.name());
        model.addAttribute("eventDetails", page.details());
        model.addAttribute("resetPath", page.resetPath());
        model.addAttribute("scenarioAction", page.scenarioAction());
        model.addAttribute("eventId", page.eventId());
        model.addAttribute("confirmedCancellations", page.confirmedCancellations());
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

    private record Page(String name, String details, String resetPath, String scenarioAction, Roster roster,
                        UUID eventId, long version, Set<String> confirmedCancellations) {}

    private record PendingRepair(RepairDraft draft, Instant expiresAt) {}
}
