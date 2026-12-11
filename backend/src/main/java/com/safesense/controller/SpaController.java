package com.safesense.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * When the React app is bundled into the jar (see the root Dockerfile), its client-side routes must
 * load index.html so that deep links such as /track/{token} or /app/route work on refresh.
 */
@Controller
public class SpaController {

    @GetMapping({"/welcome", "/login", "/register", "/app", "/app/**", "/gov", "/gov/**", "/track/**"})
    public String forwardToApp() {
        return "forward:/index.html";
    }
}
