package com.smartshipment.security;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Authentication")
@RestController
public class AuthController {
    @GetMapping("/api/auth/session")
    @Operation(summary = "Read the current admin session", description = "Public endpoint. Returns authenticated=false when logged out and initializes the SPA CSRF cookie.")
    public SessionResponse session(Principal principal) {
        return new SessionResponse(principal != null, principal == null ? null : principal.getName());
    }

    public record SessionResponse(boolean authenticated, String username) {
    }
}
