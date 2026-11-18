package com.shiftrescue.web;

import java.security.Principal;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@ControllerAdvice
@Profile("pilot")
class PilotLoginController {
    @GetMapping("/login")
    String login(Principal principal) {
        return principal == null ? "pilot-login" : "redirect:/events";
    }

    @ModelAttribute("pilotAccount")
    String pilotAccount(Principal principal) {
        return principal == null ? null : principal.getName();
    }
}
