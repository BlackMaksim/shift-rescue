package com.shiftrescue.web;

import com.shiftrescue.event.EventRosterStore;
import com.shiftrescue.rosterimport.RosterCsvImport;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "shiftrescue.pilot.accounts[0].username=alice",
        "shiftrescue.pilot.accounts[0].password=alice-fixture-test-password",
        "shiftrescue.pilot.accounts[1].username=bob",
        "shiftrescue.pilot.accounts[1].password=bob-fixture-test-password"
})
@AutoConfigureMockMvc
@ActiveProfiles("pilot")
@EnabledIfEnvironmentVariable(named = "SHIFTRESCUE_DB_TEST", matches = "1")
class PilotAccessTest {
    @Autowired MockMvc mvc;
    @Autowired EventRosterStore store;

    @Test
    void requiresLoginAndRejectsUnprotectedWrites() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isNoContent());
        mvc.perform(get("/events")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in to ShiftRescue")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        mvc.perform(post("/login").with(csrf()).param("username", "alice").param("password", "wrong"))
                .andExpect(redirectedUrl("/login?error=1"));
        var alice = signIn("alice");
        mvc.perform(post("/scenario").session(alice).param("action", "repair"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/logout").session(alice).with(csrf())).andExpect(redirectedUrl("/login?logout=1"));
        mvc.perform(get("/login?logout=1")).andExpect(status().isOk())
                .andExpect(content().string(containsString("You signed out.")));
    }

    @Test
    void limitsPilotReadsAndWritesToTheOwnerIncludingDirectUrls() throws Exception {
        UUID own = seed("Alice-only workshop", "alice");
        UUID sibling = seed("Bob-only workshop", "bob");
        UUID legacy = seed("Legacy local workshop", "");
        var alice = signIn("alice");
        var bob = signIn("bob");
        String ownUrl = "/events/" + own;

        mvc.perform(get("/events").session(alice)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Alice-only workshop")))
                .andExpect(content().string(not(containsString("Bob-only workshop"))))
                .andExpect(content().string(not(containsString("Legacy local workshop"))));
        mvc.perform(get(ownUrl).session(alice)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Alice-only workshop")));
        mvc.perform(get("/events/" + sibling).session(alice)).andExpect(status().isNotFound());
        mvc.perform(get("/events/" + legacy).session(alice)).andExpect(status().isNotFound());
        for (String endpoint : new String[]{"", "/history", "/export"}) {
            mvc.perform(get(ownUrl + endpoint).session(bob)).andExpect(status().isNotFound());
        }
        mvc.perform(post(ownUrl + "/scenario").with(csrf()).session(bob).param("action", "repair"))
                .andExpect(status().isNotFound());
        mvc.perform(post(ownUrl + "/apply").with(csrf()).session(bob)
                        .param("draftId", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
        assertThat(store.find(own, "")).isEmpty();
        assertThat(store.recent("")).noneMatch(event -> event.id().equals(own) || event.id().equals(sibling));
        assertThat(store.find(own, "alice").orElseThrow().summary().version()).isEqualTo(1);
    }

    @Test
    void importsAndAppliesRepairsAsTheSignedInCoordinator() throws Exception {
        var alice = signIn("alice");
        var form = mvc.perform(multipart("/import")
                        .file(example("volunteers")).file(example("shifts")).file(example("availability"))
                        .param("eventName", "Pilot import probe").param("timeZone", "America/Chicago")
                        .session(alice).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Save event")))
                .andReturn();
        UUID id = (UUID) form.getModelAndView().getModel().get("draftId");
        String path = "/events/" + id;
        mvc.perform(post("/import/confirm").session(alice).param("draftId", id.toString()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/import/confirm").session(alice).with(csrf()).param("draftId", id.toString()))
                .andExpect(redirectedUrl(path));
        assertThat(store.find(id, "alice")).isPresent();
        assertThat(store.find(id, "bob")).isEmpty();
        var proposal = mvc.perform(post(path + "/scenario").session(alice).with(csrf())
                        .param("action", "repair").param("cancelledVolunteerId", "lesia"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Apply repair"))).andReturn();
        UUID review = (UUID) proposal.getModelAndView().getModel().get("repairDraftId");
        mvc.perform(post(path + "/apply").session(alice).with(csrf()).param("draftId", review.toString()))
                .andExpect(redirectedUrl(path));
        assertThat(store.history(id, "alice")).singleElement().satisfies(entry ->
                assertThat(entry.actor()).isEqualTo("alice"));
    }

    private MockHttpSession signIn(String username) throws Exception {
        var result = mvc.perform(post("/login").with(csrf()).param("username", username)
                        .param("password", username + "-fixture-test-password"))
                .andExpect(status().is3xxRedirection()).andExpect(authenticated().withUsername(username)).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private UUID seed(String name, String owner) throws Exception {
        UUID id = UUID.randomUUID();
        store.create(id, RosterCsvImport.preview(name, "America/Chicago",
                bytes("volunteers"), bytes("shifts"), bytes("availability")), owner);
        return id;
    }

    private MockMultipartFile example(String name) throws Exception {
        return new MockMultipartFile(name, name + ".csv", "text/csv", bytes(name));
    }

    private byte[] bytes(String name) throws Exception {
        try (var in = new ClassPathResource("static/import-examples/" + name + ".csv").getInputStream()) {
            return in.readAllBytes();
        }
    }
}
