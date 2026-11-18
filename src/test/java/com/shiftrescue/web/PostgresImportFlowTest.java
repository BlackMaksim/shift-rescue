package com.shiftrescue.web;

import com.shiftrescue.domain.Roster;
import com.shiftrescue.domain.ShiftSlot;
import com.shiftrescue.event.EventRosterStore;
import com.shiftrescue.rosterimport.RosterCsvImport;
import java.util.UUID;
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
        assertThat(events.find(id)).isEmpty();

        mvc.perform(post("/import/confirm").param("draftId", id.toString()))
                .andExpect(status().isConflict());
        mvc.perform(post("/import/confirm").session(session).param("draftId", id.toString()))
                .andExpect(redirectedUrl(event));
        mvc.perform(post("/import/confirm").session(session).param("draftId", id.toString()))
                .andExpect(status().isConflict());
        assertThat(events.find(id)).isPresent();
        assertThat(events.recent()).filteredOn(saved -> saved.id().equals(id)).hasSize(1);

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
        assertThatThrownBy(() -> events.create(id, invalid)).isInstanceOf(DataAccessException.class);
        assertThat(events.find(id)).isEmpty();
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
