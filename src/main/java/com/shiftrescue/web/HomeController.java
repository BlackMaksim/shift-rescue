package com.shiftrescue.web;

import java.util.List;
import java.util.Set;

import com.shiftrescue.demo.DemoRosterFactory;
import com.shiftrescue.domain.AssignmentValidator;
import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.Scenario;
import com.shiftrescue.domain.Violation;
import com.shiftrescue.repair.RepairService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
class HomeController {
    private static final System.Logger LOG = System.getLogger(HomeController.class.getName());
    private final Roster roster = DemoRosterFactory.create();
    private final RepairService repairs;

    HomeController(RepairService repairs) {
        this.repairs = repairs;
    }

    @Bean
    static RepairService repairService() {
        return new RepairService();
    }

    @GetMapping("/")
    String home(Model model) {
        populate(model, new Scenario(roster, Set.of(), Set.of()));
        return "index";
    }

    @PostMapping("/scenario")
    String scenario(@RequestParam MultiValueMap<String, String> fields, Model model, HttpServletResponse response) {
        ScenarioForm form;
        try {
            form = ScenarioForm.parse(roster, fields);
        } catch (ScenarioForm.InvalidForm invalid) {
            response.setStatus(400);
            model.addAttribute("errorMessage", invalid.getMessage());
            if (invalid.scenario() != null) {
                populate(model, invalid.scenario());
                return "index";
            }
            return home(model);
        }
        populate(model, form.scenario());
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
                model.addAttribute("errorMessage", "The repair could not be verified. Try again or reset the demo.");
            }
        }
        return "index";
    }

    private void populate(Model model, Scenario scenario) {
        var current = scenario.currentAssignment();
        model.addAttribute("event", DemoRosterFactory.EVENT_NAME);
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
}
