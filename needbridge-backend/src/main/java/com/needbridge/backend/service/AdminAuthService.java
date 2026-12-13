package com.needbridge.backend.service;

import com.needbridge.backend.dto.AuthDtos.AuthResponse;
import com.needbridge.backend.model.AuditLog;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.AuditLogRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.AdminAuthException;
import com.needbridge.backend.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Administrator authentication and administrator account creation.
 *
 * Rules:
 * - Sign-in uses the existing username/password authentication and JWT mechanism.
 * - The account must carry the ADMIN role, checked on the server after authentication.
 * - The first administrator needs the ADMIN_SIGNUP_KEY environment variable.
 * - If an administrator already exists, the sign-up key creates nothing (409).
 *   A new administrator is then created only by an authenticated administrator.
 * - Every attempt is written to the audit log. The key is never logged.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminAuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final AuditLogRepository auditLogRepository;

    /** ADMIN_SECRET_KEY is kept as a fallback so existing deployments keep working. */
    @Value("${ADMIN_SIGNUP_KEY:${ADMIN_SECRET_KEY:}}")
    private String adminSignupKey;

    public boolean isSignupKeyConfigured() {
        return adminSignupKey != null && !adminSignupKey.isBlank();
    }

    public boolean adminExists() {
        return userRepository.countByRolesContaining(Role.ADMIN) > 0;
    }

    /**
     * Signs in with email and password, then checks the ADMIN role.
     * A wrong password and an unknown email give the same message, so the
     * endpoint does not reveal which accounts exist.
     */
    public AuthResponse login(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            throw new AdminAuthException(400, "Email and password are required");
        }

        User user = findUserByEmail(email);
        if (user == null) {
            audit(null, email, "ADMIN_LOGIN_FAILED", AuditLog.AuditOutcome.FAILURE, "Unknown email");
            throw new AdminAuthException(401, "Invalid email or password");
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(user.getUsername(), password));
            if (authentication == null || !authentication.isAuthenticated()) {
                throw new AdminAuthException(401, "Invalid email or password");
            }
        } catch (AuthenticationException e) {
            audit(null, user.getUsername(), "ADMIN_LOGIN_FAILED", AuditLog.AuditOutcome.FAILURE, "Bad password");
            throw new AdminAuthException(401, "Invalid email or password");
        }

        if (user.getRoles() == null || !user.getRoles().contains(Role.ADMIN)) {
            audit(null, user.getUsername(), "ADMIN_LOGIN_REJECTED", AuditLog.AuditOutcome.REJECTED,
                    "Account is not an administrator");
            throw new AdminAuthException(403, "This account is not an administrator");
        }

        String token = jwtService.generateToken(user);
        audit(null, user.getUsername(), "ADMIN_LOGIN", AuditLog.AuditOutcome.SUCCESS, "Administrator signed in");

        return new AuthResponse(token, user.getUsername(), user.getEmail(), Role.ADMIN.name(), user.getVerificationStatus());
    }

    /**
     * Creates the first administrator. The sign-up key is required and is checked
     * on the server. When an administrator already exists, nothing is created.
     */
    @Transactional
    public AuthResponse registerFirstAdmin(String username, String email, String password, String signupKey) {
        if (!isSignupKeyConfigured()) {
            throw new AdminAuthException(503, "Administrator sign-up is not configured on this server");
        }
        if (!keyMatches(signupKey)) {
            audit(null, username, "ADMIN_CREATE_REJECTED", AuditLog.AuditOutcome.FAILURE,
                    "Invalid administrator sign-up key");
            throw new AdminAuthException(403, "Invalid administrator sign-up key");
        }
        if (adminExists()) {
            audit(null, username, "ADMIN_CREATE_REJECTED", AuditLog.AuditOutcome.BLOCKED,
                    "An administrator already exists");
            throw new AdminAuthException(409,
                    "An administrator already exists. Ask an existing administrator to create your account.");
        }
        return createAdmin(username, email, password, null);
    }

    /**
     * Creates an additional administrator. Only an authenticated administrator
     * reaches this method, through the controller method security rule.
     */
    @Transactional
    public AuthResponse createAdmin(String username, String email, String password, String actor) {
        String cleanUsername = username == null ? null : username.trim();
        String cleanEmail = email == null ? null : email.trim().toLowerCase(Locale.ROOT);

        if (cleanUsername == null || cleanUsername.isBlank()) {
            throw new AdminAuthException(400, "Username is required");
        }
        if (cleanEmail == null || cleanEmail.isBlank()) {
            throw new AdminAuthException(400, "Email is required");
        }
        if (password == null || password.length() < 8) {
            throw new AdminAuthException(400, "Password must be at least 8 characters");
        }
        if (userRepository.existsByUsername(cleanUsername)) {
            throw new AdminAuthException(400, "Username already exists");
        }
        if (userRepository.existsByEmail(cleanEmail)) {
            throw new AdminAuthException(400, "Email already exists");
        }

        User admin = User.builder()
                .username(cleanUsername)
                .email(cleanEmail)
                .password(passwordEncoder.encode(password))
                .roles(List.of(Role.ADMIN))
                .verified(true)
                .verificationStatus("VERIFIED")
                .build();

        // Build the token before saving so a token failure cannot leave an orphan account.
        String token = jwtService.generateToken(admin);
        userRepository.save(admin);

        audit(actor, cleanUsername, "ADMIN_CREATED", AuditLog.AuditOutcome.SUCCESS,
                actor == null ? "Initial administrator created with the sign-up key"
                        : "Administrator created by " + actor);

        return new AuthResponse(token, admin.getUsername(), admin.getEmail(), Role.ADMIN.name(), "VERIFIED");
    }

    private User findUserByEmail(String email) {
        String cleanEmail = email.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(cleanEmail).orElse(null);
        if (user == null) {
            // Accounts created before email normalisation may keep mixed case.
            user = userRepository.findByEmail(email.trim()).orElse(null);
        }
        return user;
    }

    private boolean keyMatches(String candidate) {
        if (candidate == null) {
            return false;
        }
        return MessageDigest.isEqual(
                adminSignupKey.getBytes(StandardCharsets.UTF_8),
                candidate.getBytes(StandardCharsets.UTF_8));
    }

    private void audit(String actor, String targetUsername, String action, AuditLog.AuditOutcome outcome, String details) {
        try {
            auditLogRepository.save(AuditLog.builder()
                    .username(actor != null ? actor : "anonymous")
                    .action(action)
                    .resourceType("ADMIN_ACCOUNT")
                    .resourceId(targetUsername)
                    .details(details)
                    .outcome(outcome)
                    .createdAt(Instant.now())
                    .build());
        } catch (Exception e) {
            // Audit logging must never block authentication.
            log.warn("Could not write admin auth audit log: {}", e.getMessage());
        }
    }
}
