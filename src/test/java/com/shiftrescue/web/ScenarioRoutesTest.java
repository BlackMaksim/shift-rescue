package com.shiftrescue.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ScenarioRoutesTest {
    @Autowired MockMvc mvc;

    private MockHttpServletRequestBuilder scenario(String action, String... people) {
        return post("/scenario").param("action", action).param("cancelledVolunteerId", people);
    }

    @Test
    void updateAndResetRenderOnlyTheSubmittedScenario() throws Exception {
        mvc.perform(scenario("update", "alex")).andExpect(status().isOk())
                .andExpect(content().string(containsString("5 of 6 slots currently covered.")))
                .andExpect(content().string(containsString("Uncovered")))
                .andExpect(content().string(not(containsString(">Proposed<"))));
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("6 of 6 slots currently covered.")))
                .andExpect(content().string(not(containsString("Uncovered"))))
                .andExpect(content().string(not(containsString("Direct replacement result"))));
    }

    @Test
    void directChecksLeaveTheVacancyOpen() throws Exception {
        mvc.perform(scenario("try", "alex").param("vacantSlotId", "desk").param("candidateVolunteerId", "dev"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Dev lacks required skills for Help desk (support)")))
                .andExpect(content().string(containsString("Uncovered")));
        mvc.perform(scenario("try", "farah").param("vacantSlotId", "floor").param("candidateVolunteerId", "hana"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Hana can cover Floor support directly.")))
                .andExpect(content().string(containsString("5 of 6 slots currently covered.")));
    }

    @Test
    void repairRendersVerifiedAssignmentsAndLockConflicts() throws Exception {
        mvc.perform(scenario("repair", "alex")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Minimum: 3 changed slots.")))
                .andExpect(content().string(containsString("Verified. 6 of 6 slots covered.")))
                .andExpect(content().string(containsString(">Proposed<")))
                .andExpect(content().string(containsString(">Changed<")));
        for (String lock : new String[]{"registration", "desk"}) {
            var blocked = mvc.perform(scenario("repair", "alex").param("lockedSlotIds", lock))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("No valid repair with these constraints.")))
                    .andExpect(content().string(not(containsString(">Proposed<"))))
                    .andExpect(content().string(not(containsString("Verified."))));
            if (lock.equals("desk")) {
                blocked.andExpect(content().string(containsString("Help desk is locked to Alex, who cancelled.")));
            }
        }
    }

    @Test
    void rejectsMalformedAndStaleSubmissionsWithAResetLink() throws Exception {
        var requests = java.util.List.of(
                scenario("try", "farah").param("vacantSlotId", "desk").param("candidateVolunteerId", "bea"),
                scenario("update", "nobody"), scenario("update", "alex", "alex"), scenario("update", "", "bea"),
                scenario("update", "").param("lockedSlotIds", "desk", "desk"),
                scenario("update", "").param("lockedSlotIds", "unknown"), scenario("repair", "x".repeat(65)),
                scenario("try", "alex").param("vacantSlotId", "desk"), scenario("unknown", ""),
                scenario("repair", "alex").param("action", "try"), post("/scenario"));
        for (var request : requests) {
            mvc.perform(request).andExpect(status().isBadRequest())
                    .andExpect(content().string(containsString("Scenario error")))
                    .andExpect(content().string(containsString("Reset demo")));
        }
    }

    @Test
    void repairsTwoCancellationsTogetherAndKeepsTheSelections() throws Exception {
        mvc.perform(scenario("update", "farah", "alex")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Alex, Farah cancelled")))
                .andExpect(content().string(containsString("4 of 6 slots currently covered.")));
        mvc.perform(scenario("repair", "alex", "farah")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Minimum: 4 changed slots.")))
                .andExpect(content().string(containsString("Verified. 6 of 6 slots covered.")))
                .andExpect(content().string(matchesPattern("(?s).*name=\"cancelledVolunteerId\" value=\"alex\"\\s+checked.*")))
                .andExpect(content().string(matchesPattern("(?s).*name=\"cancelledVolunteerId\" value=\"farah\"\\s+checked.*")))
                .andExpect(model().attribute("cancelledIds", java.util.Set.of("alex", "farah")));
        mvc.perform(scenario("repair", "alex", "bea")).andExpect(status().isOk())
                .andExpect(content().string(containsString("No valid repair with these constraints.")))
                .andExpect(content().string(not(containsString(">Proposed<"))));
        mvc.perform(scenario("repair", "alex", "farah").param("lockedSlotIds", "desk"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Help desk is locked to Alex, who cancelled.")));
        mvc.perform(scenario("try", "alex", "farah").param("vacantSlotId", "registration")
                        .param("candidateVolunteerId", "hana"))
                .andExpect(status().isBadRequest())
                .andExpect(model().attribute("cancelledIds", java.util.Set.of("alex", "farah")));
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("6 of 6 slots currently covered.")))
                .andExpect(model().attribute("cancelledIds", java.util.Set.of()));
    }

    @Test
    void ignoresInactiveTryControlsAndAcceptsAnExplicitEmptyCancellation() throws Exception {
        mvc.perform(scenario("update", "").param("vacantSlotId", "desk").param("candidateVolunteerId", ""))
                .andExpect(status().isOk()).andExpect(content().string(containsString("6 of 6 slots currently covered.")));
    }
}
