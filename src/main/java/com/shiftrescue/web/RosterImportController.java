package com.shiftrescue.web;

import com.shiftrescue.rosterimport.RosterCsvImport;
import com.shiftrescue.rosterimport.RosterCsvImport.InvalidImport;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartHttpServletRequest;

@Controller
class RosterImportController {
    @GetMapping("/import")
    String form() {
        return "roster-import";
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    String preview(@RequestParam(defaultValue = "") String eventName,
                   @RequestParam(defaultValue = "") String timeZone,
                   MultipartHttpServletRequest request, Model model, HttpServletResponse response) {
        model.addAttribute("eventName", eventName.length() <= 100 ? eventName : "");
        model.addAttribute("timeZone", timeZone.length() <= 100 ? timeZone : "");
        try {
            model.addAttribute("preview", RosterCsvImport.preview(eventName, timeZone,
                    read(request, "volunteers", "volunteers.csv"),
                    read(request, "shifts", "shifts.csv"),
                    read(request, "availability", "availability.csv")));
        } catch (InvalidImport | UploadProblem failure) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("errorMessage", failure.getMessage());
        }
        return "roster-import";
    }

    private byte[] read(MultipartHttpServletRequest request, String field, String fileName) {
        var files = request.getFiles(field);
        if (files.size() != 1 || files.getFirst().isEmpty()) {
            throw new UploadProblem("Choose one nonempty file for " + fileName + ".");
        }
        var file = files.getFirst();
        if (file.getSize() > RosterCsvImport.MAX_FILE_BYTES) {
            throw new UploadProblem(fileName + ". The maximum file size is 128 KiB.");
        }
        try {
            return file.getBytes();
        } catch (IOException failure) {
            throw new UploadProblem(fileName + ". The upload could not be read. Choose the file again.");
        }
    }

    private static final class UploadProblem extends RuntimeException {
        UploadProblem(String message) {
            super(message);
        }
    }
}
