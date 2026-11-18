package com.shiftrescue.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RosterImportRoutesTest {
    @Autowired MockMvc mvc;

    @Test
    void validatesAnUploadAndShowsAnEscapedPreview() throws Exception {
        mvc.perform(get("/import")).andExpect(status().isOk())
                .andExpect(content().string(containsString("volunteers.csv")));
        mvc.perform(multipart("/import")
                    .file(example("volunteers")).file(example("shifts")).file(example("availability"))
                    .param("eventName", "Workshop <demo>").param("timeZone", "America/Chicago"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Workshop &lt;demo&gt;")))
                .andExpect(content().string(containsString("3 volunteers · 2 assignments")))
                .andExpect(content().string(containsString("Леся, координатор")));
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("6 of 6 slots currently covered.")));
    }

    @Test
    void displaysFileErrorsWithoutRenderingAnyPreview() throws Exception {
        mvc.perform(multipart("/import").file(example("volunteers")).file(example("shifts"))
                    .param("eventName", "Workshop").param("timeZone", "America/Chicago"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("availability.csv")))
                .andExpect(content().string(not(containsString("Try this roster"))));
    }

    @Test
    void repairsTheImportedRosterInTheUploadingBrowser() throws Exception {
        var upload = mvc.perform(multipart("/import")
                    .file(example("volunteers")).file(example("shifts")).file(example("availability"))
                    .param("eventName", "Park Ticket").param("timeZone", "America/Chicago"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Try this roster")))
                .andExpect(content().string(not(containsString("Save event"))))
                .andReturn();
        var session = (MockHttpSession) upload.getRequest().getSession(false);
        String trial = "/import/try/" + upload.getModelAndView().getModel().get("draftId");

        mvc.perform(get(trial)).andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Check the files again.")));
        mvc.perform(post(trial + "/scenario").param("action", "repair").param("cancelledVolunteerId", "lesia"))
                .andExpect(status().isNotFound());
        mvc.perform(get(trial).session(session)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(containsString("Park Ticket")))
                .andExpect(content().string(containsString("2 of 2 slots currently covered.")));
        mvc.perform(post(trial + "/scenario").session(session)
                    .param("action", "repair").param("cancelledVolunteerId", "lesia"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Minimum: 1 changed slot.")))
                .andExpect(content().string(containsString("Verified. 2 of 2 slots covered.")))
                .andExpect(content().string(containsString("Софія")))
                .andExpect(content().string(not(containsString("Apply repair"))));
        mvc.perform(get(trial).session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("2 of 2 slots currently covered.")));
    }

    @Test
    void aNewUploadReplacesThePreviousTemporaryRoster() throws Exception {
        var session = new MockHttpSession();
        var first = mvc.perform(multipart("/import").session(session)
                    .file(example("volunteers")).file(example("shifts")).file(example("availability"))
                    .param("eventName", "First roster").param("timeZone", "America/Chicago"))
                .andExpect(status().isOk()).andReturn();
        var second = mvc.perform(multipart("/import").session(session)
                    .file(example("volunteers")).file(example("shifts")).file(example("availability"))
                    .param("eventName", "Second roster").param("timeZone", "America/Chicago"))
                .andExpect(status().isOk()).andReturn();
        mvc.perform(get("/import/try/" + first.getModelAndView().getModel().get("draftId")).session(session))
                .andExpect(status().isNotFound());
        mvc.perform(get("/import/try/" + second.getModelAndView().getModel().get("draftId")).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Second roster")));
    }

    private MockMultipartFile example(String name) throws Exception {
        String file = name + ".csv";
        try (var input = new ClassPathResource("static/import-examples/" + file).getInputStream()) {
            return new MockMultipartFile(name, file, "text/csv", input);
        }
    }
}
