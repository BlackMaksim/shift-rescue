package com.shiftrescue.web;

import com.shiftrescue.event.EventRosterStore;
import com.shiftrescue.rosterimport.RosterCsvImport;
import com.shiftrescue.rosterimport.RosterCsvImport.InvalidImport;
import com.shiftrescue.rosterimport.RosterCsvImport.Preview;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.TransactionException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.util.WebUtils;

@Controller
class RosterImportController {
    private static final String DRAFT_KEY = RosterImportController.class.getName() + ".draft";
    private static final Duration DRAFT_LIFETIME = Duration.ofMinutes(15);
    private static final System.Logger LOG = System.getLogger(RosterImportController.class.getName());
    private final Optional<EventRosterStore> events;

    RosterImportController(Optional<EventRosterStore> events) {
        this.events = events;
    }

    @GetMapping("/import")
    String form(Model model) {
        model.addAttribute("canSave", events.isPresent());
        return "roster-import";
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    String preview(@RequestParam(defaultValue = "") String eventName,
                   @RequestParam(defaultValue = "") String timeZone,
                   MultipartHttpServletRequest request, Model model, HttpServletResponse response, Principal principal) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        model.addAttribute("eventName", eventName.length() <= 100 ? eventName : "");
        model.addAttribute("timeZone", timeZone.length() <= 100 ? timeZone : "");
        try {
            Preview preview = RosterCsvImport.preview(eventName, timeZone,
                    read(request, "volunteers", "volunteers.csv"),
                    read(request, "shifts", "shifts.csv"),
                    read(request, "availability", "availability.csv"));
            model.addAttribute("preview", preview);
            var draft = new Draft(UUID.randomUUID(), preview, PilotSecurity.owner(principal), Instant.now().plus(DRAFT_LIFETIME));
            HttpSession session = request.getSession();
            synchronized (WebUtils.getSessionMutex(session)) {
                session.setAttribute(DRAFT_KEY, draft);
            }
            model.addAttribute("draftId", draft.id());
        } catch (InvalidImport | UploadProblem failure) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("errorMessage", failure.getMessage());
        }
        return form(model);
    }

    @PostMapping("/import/confirm")
    String confirm(@RequestParam UUID draftId, HttpServletRequest request, Model model, HttpServletResponse response, Principal principal) {
        if (events.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return form(model);
        }
        String owner = PilotSecurity.owner(principal);
        HttpSession session = request.getSession(false);
        Draft draft = validDraft(session, draftId, owner);
        if (draft == null) {
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            model.addAttribute("errorMessage", "This preview expired or was replaced. Check the files again before saving.");
            return form(model);
        }

        try {
            events.orElseThrow().create(draft.id(), draft.preview(), owner);
        } catch (DataAccessException | TransactionException failure) {
            LOG.log(System.Logger.Level.ERROR, "Could not save imported event " + draftId + " ("
                    + failure.getClass().getSimpleName() + ")");
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            model.addAttribute("preview", draft.preview());
            model.addAttribute("draftId", draft.id());
            model.addAttribute("errorMessage", "The event could not be saved. Try again.");
            return form(model);
        }

        synchronized (WebUtils.getSessionMutex(session)) {
            if (session.getAttribute(DRAFT_KEY) == draft) {
                session.removeAttribute(DRAFT_KEY);
            }
        }
        return "redirect:/events/" + draft.id();
    }

    static Optional<Preview> findPreview(HttpSession session, UUID draftId, String owner) {
        return Optional.ofNullable(validDraft(session, draftId, owner)).map(Draft::preview);
    }

    private static Draft validDraft(HttpSession session, UUID draftId, String owner) {
        Draft draft = session == null ? null : (Draft) session.getAttribute(DRAFT_KEY);
        if (draft == null || !draft.id().equals(draftId) || !draft.owner().equals(owner)
                || !draft.expiresAt().isAfter(Instant.now())) {
            return null;
        }
        return draft;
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

    private record Draft(UUID id, Preview preview, String owner, Instant expiresAt) {}

    private static final class UploadProblem extends RuntimeException {
        UploadProblem(String message) {
            super(message);
        }
    }
}
