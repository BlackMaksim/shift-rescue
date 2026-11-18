package com.shiftrescue.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
                .andExpect(content().string(not(containsString("Validated preview."))));
    }

    private MockMultipartFile example(String name) throws Exception {
        String file = name + ".csv";
        try (var input = new ClassPathResource("static/import-examples/" + file).getInputStream()) {
            return new MockMultipartFile(name, file, "text/csv", input);
        }
    }
}
