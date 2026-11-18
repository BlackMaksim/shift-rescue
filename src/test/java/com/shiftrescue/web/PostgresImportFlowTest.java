package com.shiftrescue.web;

import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.ShiftSlot;
import com.shiftrescue.event.EventRosterStore;
import com.shiftrescue.event.RepairDraft;
import com.shiftrescue.domain.Scenario;
import com.shiftrescue.repair.RepairResult.Proposal;
import com.shiftrescue.repair.RepairService;
import com.shiftrescue.rosterimport.RosterCsvImport;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named = "SHIFTRESCUE_DB_TEST", matches = "1")
class PostgresImportFlowTest {
    @Autowired MockMvc mvc;
    @Autowired EventRosterStore events;

    @Test
    void confirmsOnlyFromOwningSessionAndUsesTheSavedRosterForRepair() throws Exception {
        var result = mvc.perform(multipart("/import")
                        .file(example("volunteers")).file(example("shifts")).file(example("availability"))
                        .param("eventName", "Postgres integration workshop").param("timeZone", "America/Chicago"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Save event")))
                .andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        UUID id = (UUID) result.getModelAndView().getModel().get("draftId");
        String event = "/events/" + id;
        assertThat(events.find(id, "")).isEmpty();

        mvc.perform(post("/import/confirm").param("draftId", id.toString()))
                .andExpect(status().isConflict());
        mvc.perform(post("/import/confirm").session(session).param("draftId", id.toString()))
                .andExpect(redirectedUrl(event));
        mvc.perform(post("/import/confirm").session(session).param("draftId", id.toString()))
                .andExpect(status().isConflict());
        assertThat(events.find(id, "")).isPresent();
        assertThat(events.recent("")).filteredOn(saved -> saved.id().equals(id)).hasSize(1);

        mvc.perform(get(event)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Postgres integration workshop")))
                .andExpect(content().string(containsString("2 of 2 slots currently covered.")))
                .andExpect(content().string(containsString("Леся, координатор")));
        mvc.perform(post(event + "/scenario").param("action", "repair").param("cancelledVolunteerId", "lesia"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Minimum: 1 changed slot.")))
                .andExpect(content().string(containsString("Софія")));
        mvc.perform(get("/events")).andExpect(status().isOk())
                .andExpect(content().string(containsString(event)));
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Postgres integration workshop"))));
    }

    @Test
    void rollsBackTheEntireImportIfAChildInsertFails() throws Exception {
        var preview = RosterCsvImport.preview("Rollback probe", "America/Chicago",
                bytes("volunteers"), bytes("shifts"), bytes("availability"));
        var shifts = preview.roster().slots().stream()
                .map(slot -> new ShiftSlot(slot.id(), "A".repeat(101), slot.start(), slot.end(), slot.requiredSkills()))
                .toList();
        var invalid = new RosterCsvImport.Preview(preview.name(), preview.date(), preview.zone(), preview.offset(),
                new Roster(shifts, preview.roster().volunteers(), preview.roster().originalAssignment()));
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> events.create(id, invalid, "")).isInstanceOf(DataAccessException.class);
        assertThat(events.find(id, "")).isEmpty();
    }

    @Test
    void appliesTheReviewedProposalOnceAndShowsTheSavedRosterHistoryAndCsv() throws Exception {
        UUID id = createEvent("=Formula probe workshop");
        UUID otherEvent = createEvent("Another event");
        String event = "/events/" + id;
        var page = mvc.perform(post(event + "/scenario").param("action", "repair")
                        .param("cancelledVolunteerId", "lesia"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Apply repair")))
                .andReturn();
        UUID draftId = (UUID) page.getModelAndView().getModel().get("repairDraftId");
        var session = (MockHttpSession) page.getRequest().getSession(false);
        assertThat(events.find(id, "").orElseThrow().summary().version()).isEqualTo(1);
        assertThat(events.history(id, "")).isEmpty();

        mvc.perform(post(event + "/apply").param("draftId", draftId.toString()))
                .andExpect(status().isConflict());
        mvc.perform(post("/events/" + otherEvent + "/apply").session(session).param("draftId", draftId.toString()))
                .andExpect(status().isConflict());
        mvc.perform(post(event + "/apply").session(session).param("draftId", draftId.toString()))
                .andExpect(redirectedUrl(event));
        mvc.perform(post(event + "/apply").session(session).param("draftId", draftId.toString()))
                .andExpect(status().isConflict())
                .andExpect(content().string(containsString("The roster changed")));

        var saved = events.find(id, "").orElseThrow();
        assertThat(saved.summary().version()).isEqualTo(2);
        assertThat(saved.cancellations()).containsExactly("lesia");
        assertThat(saved.roster().originalAssignment()).containsEntry("desk", "sofia");
        mvc.perform(get(event)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Version 2")))
                .andExpect(content().string(containsString("Confirmed")))
                .andExpect(content().string(containsString("2 of 2 slots currently covered.")));
        mvc.perform(post(event + "/scenario").param("action", "repair").param("cancelledVolunteerId", "sofia"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No valid repair with these constraints.")));
        mvc.perform(get(event + "/history")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Minimum proven")))
                .andExpect(content().string(containsString("Леся, координатор")))
                .andExpect(content().string(containsString("Софія")));
        mvc.perform(get(event + "/export")).andExpect(status().isOk())
                .andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(content().string(containsString("'=Formula probe workshop,2,America/Chicago,desk")))
                .andExpect(content().string(containsString("sofia,Софія")));
        assertThat(events.history(id, "")).singleElement().satisfies(entry ->
                assertThat(entry.changes()).containsExactly(new EventRosterStore.ShiftChange("Help desk", "Леся, координатор", "Софія")));
        assertThat(events.find(otherEvent, "").orElseThrow().summary().version()).isEqualTo(1);
    }

    @Test
    void competingRepairsFromTheSameVersionCommitOnlyOneRevision() throws Exception {
        UUID event = createEvent("Concurrent approvals");
        var first = draft(event, UUID.randomUUID());
        var second = draft(event, UUID.randomUUID());
        var ready = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var left = pool.submit(() -> {
                ready.await(5, TimeUnit.SECONDS);
                return events.apply(first, "");
            });
            var right = pool.submit(() -> {
                ready.await(5, TimeUnit.SECONDS);
                return events.apply(second, "");
            });
            assertThat(left.get(10, TimeUnit.SECONDS)).isNotEqualTo(right.get(10, TimeUnit.SECONDS));
        }
        assertThat(events.find(event, "").orElseThrow().summary().version()).isEqualTo(2);
        assertThat(events.history(event, "")).hasSize(1);
    }

    @Test
    void rejectsAnInvalidProposalAndRollsBackIfTheHistoryWriteFails() throws Exception {
        UUID target = createEvent("Rollback target");
        var valid = draft(target, UUID.randomUUID());
        var incorrect = new RepairDraft(valid.id(), target, 1L, valid.cancellations(), Set.of(),
                valid.outcome(), new Proposal(Map.of("desk", "lesia", "registration", "danylo"), 0));
        assertThatThrownBy(() -> events.apply(incorrect, "")).isInstanceOf(EventRosterStore.RejectedRepair.class);

        UUID other = createEvent("Reserved history ID");
        assertThat(events.apply(draft(other, valid.id()), "")).isTrue();
        assertThatThrownBy(() -> events.apply(valid, "")).isInstanceOf(DataAccessException.class);

        var saved = events.find(target, "").orElseThrow();
        assertThat(saved.summary().version()).isEqualTo(1);
        assertThat(saved.roster().originalAssignment()).containsEntry("desk", "lesia");
        assertThat(saved.cancellations()).isEmpty();
        assertThat(events.history(target, "")).isEmpty();
    }

    @Test
    void appliesEveryShiftInAChainAndUsesTheNewBaseline() {
        UUID id = UUID.randomUUID();
        var roster = com.shiftrescue.demo.DemoRosterFactory.create();
        events.create(id, new RosterCsvImport.Preview("Chain workshop", java.time.LocalDate.of(2026, 11, 18),
                java.time.ZoneId.of("America/Chicago"), java.time.ZoneOffset.ofHours(-6), roster), "");
        var scenario = new Scenario(roster, Set.of("alex"), Set.of());
        var result = new RepairService().repair(scenario);
        var proposal = result.proposal().orElseThrow();
        assertThat(proposal.changedSlots()).isEqualTo(3);
        assertThat(events.apply(new RepairDraft(UUID.randomUUID(), id, 1, scenario.cancelledVolunteerIds(),
                scenario.lockedSlotIds(), result.status(), proposal), "")).isTrue();

        var saved = events.find(id, "").orElseThrow();
        assertThat(saved.roster().originalAssignment()).isEqualTo(proposal.assignment());
        assertThat(saved.cancellations()).containsExactly("alex");
        assertThat(events.history(id, "")).singleElement().satisfies(entry -> assertThat(entry.changes()).hasSize(3));
        var next = new RepairService().repair(new Scenario(saved.roster(), saved.cancellations(), Set.of()));
        assertThat(next.proposal().orElseThrow().changedSlots()).isZero();
    }

    private UUID createEvent(String name) throws Exception {
        UUID id = UUID.randomUUID();
        events.create(id, RosterCsvImport.preview(name, "America/Chicago",
                bytes("volunteers"), bytes("shifts"), bytes("availability")), "");
        return id;
    }

    private RepairDraft draft(UUID eventId, UUID draftId) {
        var saved = events.find(eventId, "").orElseThrow();
        var cancellations = Set.of("lesia");
        var result = new RepairService().repair(new Scenario(saved.roster(), cancellations, Set.of()));
        return new RepairDraft(draftId, eventId, saved.summary().version(), cancellations, Set.of(),
                result.status(), result.proposal().orElseThrow());
    }

    private MockMultipartFile example(String name) throws Exception {
        return new MockMultipartFile(name, name + ".csv", "text/csv", bytes(name));
    }

    private byte[] bytes(String name) throws Exception {
        try (var input = new ClassPathResource("static/import-examples/" + name + ".csv").getInputStream()) {
            return input.readAllBytes();
        }
    }
}
