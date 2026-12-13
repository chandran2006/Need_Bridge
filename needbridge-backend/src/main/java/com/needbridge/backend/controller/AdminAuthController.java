package com.needbridge.backend.controller;

import com.needbridge.backend.dto.AuthDtos.AdminCreateRequest;
import com.needbridge.backend.dto.AuthDtos.AdminLoginRequest;
import com.needbridge.backend.dto.AuthDtos.AdminRegisterRequest;
import com.needbridge.backend.service.AdminAuthService;
import com.needbridge.backend.security.AdminRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Administrator sign-in and administrator account creation.
 *
 * /login and /register are open, but both are rate limited and audited.
 * /administrators requires an authenticated administrator.
 */
@RestController
@RequestMapping("/api/v1/admin-auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private static final int LOGIN_MAX_ATTEMPTS = 10;
    private static final int REGISTER_MAX_ATTEMPTS = 5;
    private static final long WINDOW_SECONDS = 900; // 15 minutes

    private final AdminAuthService adminAuthService;
    private final AdminRateLimiter rateLimiter;

    /** Tells the setup page whether an administrator exists and whether the key is configured. */
    @GetMapping("/setup-status")
    public ResponseEntity<?> setupStatus() {
        return ResponseEntity.ok(Map.of(
                "adminExists", adminAuthService.adminExists(),
                "signupKeyConfigured", adminAuthService.isSignupKeyConfigured()));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody AdminLoginRequest request, HttpServletRequest httpRequest) {
        String key = "admin-login:" + clientIp(httpRequest);
        if (!rateLimiter.tryAcquire(key, LOGIN_MAX_ATTEMPTS, WINDOW_SECONDS)) {
            return ResponseEntity.status(429)
                    .body(Map.of("error", "Too many administrator sign-in attempts. Try again in 15 minutes."));
        }
        return ResponseEntity.ok(adminAuthService.login(request.email(), request.password()));
    }

    /** Creates the first administrator. Requires the ADMIN_SIGNUP_KEY environment variable. */
    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody AdminRegisterRequest request, HttpServletRequest httpRequest) {
        String key = "admin-register:" + clientIp(httpRequest);
        if (!rateLimiter.tryAcquire(key, REGISTER_MAX_ATTEMPTS, WINDOW_SECONDS)) {
            return ResponseEntity.status(429)
                    .body(Map.of("error", "Too many administrator sign-up attempts. Try again in 15 minutes."));
        }
        return ResponseEntity.ok(adminAuthService.registerFirstAdmin(
                request.username(), request.email(), request.password(), request.adminSecretKey()));
    }

    /** Adds an administrator. Only an existing administrator can call this. */
    @PostMapping("/administrators")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createAdministrator(@Valid @RequestBody AdminCreateRequest request,
                                                 Authentication authentication) {
        String actor = authentication != null ? authentication.getName() : null;
        return ResponseEntity.ok(adminAuthService.createAdmin(
                request.username(), request.email(), request.password(), actor));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
