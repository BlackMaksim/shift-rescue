package com.shiftrescue.web;

import com.shiftrescue.domain.Scenario;
import com.shiftrescue.repair.RepairResult;
import com.shiftrescue.repair.RepairService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RepairOutcomePageTest {
    @Autowired MockMvc mvc;
    @MockitoBean RepairService repairs;

    @Test
    void cutoffWithCandidateShowsOnlyAnUnprovenCost() throws Exception {
        when(repairs.repair(any())).thenAnswer(call -> {
            Scenario scenario = call.getArgument(0);
            var valid = new RepairService().repair(scenario);
            return new RepairResult(RepairResult.Status.FEASIBLE_UNPROVEN, valid.proposal(), Optional.empty(), 8, 100);
        });
        mvc.perform(post("/scenario").param("action", "repair").param("cancelledVolunteerId", "alex"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Minimum not verified.")))
                .andExpect(content().string(containsString("Verified. 6 of 6 slots covered.")))
                .andExpect(content().string(not(containsString("Minimum:"))));
    }

    @Test
    void cutoffWithoutCandidateAndInternalFailureSuppressProposals() throws Exception {
        when(repairs.repair(any())).thenReturn(new RepairResult(RepairResult.Status.UNFINISHED,
                Optional.empty(), Optional.empty(), 0, 1)).thenThrow(new IllegalStateException("test failure"));
        var request = post("/scenario").param("action", "repair").param("cancelledVolunteerId", "alex");
        mvc.perform(request).andExpect(status().isOk())
                .andExpect(content().string(containsString("Search stopped before finding a valid repair.")))
                .andExpect(content().string(not(containsString(">Proposed<"))));
        mvc.perform(request).andExpect(status().isInternalServerError())
                .andExpect(content().string(containsString("5 of 6 slots currently covered.")))
                .andExpect(content().string(containsString("Try again or reset the demo.")))
                .andExpect(content().string(not(containsString("test failure"))))
                .andExpect(content().string(not(containsString(">Proposed<"))));
    }
}
