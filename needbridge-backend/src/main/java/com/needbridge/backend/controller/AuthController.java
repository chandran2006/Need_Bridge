package com.needbridge.backend.controller;

import com.needbridge.backend.dto.AuthDtos.*;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.AdminAuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final AdminAuthService adminAuthService;

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Username already exists"));
        }
        if (userRepository.existsByEmail(request.email())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email already exists"));
        }

        Role role;
        try {
            role = Role.valueOf(request.role().toUpperCase());
        } catch (Exception e) {
            role = Role.REQUESTER;
        }

        if (role == Role.ADMIN) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin registration is not permitted via public endpoint"));
        }

        User user = User.builder()
                .username(request.username())
                .password(passwordEncoder.encode(request.password()))
                .email(request.email())
                .roles(List.of(role))
                .build();

        // Build the token before saving so a token failure cannot leave an orphan account.
        String token = jwtService.generateToken(user);
        userRepository.save(user);

        return ResponseEntity.ok(new AuthResponse(token, user.getUsername(), user.getEmail(), role.name(), user.getVerificationStatus()));
    }

    /**
     * Legacy path kept for older clients. All administrator creation now goes
     * through AdminAuthService, which owns the sign-up key, the duplicate
     * administrator guard, rate limiting and audit logging.
     */
    @PostMapping("/admin-register")
    public ResponseEntity<?> adminRegister(@Valid @RequestBody AdminRegisterRequest request) {
        return ResponseEntity.ok(adminAuthService.registerFirstAdmin(
                request.username(), request.email(), request.password(), request.adminSecretKey()));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        } catch (org.springframework.security.core.AuthenticationException e) {
            return ResponseEntity.status(401).body(Map.of("error", "Invalid username or password"));
        }

        SecurityContextHolder.getContext().setAuthentication(authentication);
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> new RuntimeException("User not found"));

        String token = jwtService.generateToken(user);
        return ResponseEntity.ok(new AuthResponse(
                token, user.getUsername(), user.getEmail(),
                user.getRoles().get(0).name(), user.getVerificationStatus()));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me() {
        User user = getCurrentUser();
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        }
        return ResponseEntity.ok(toProfileResponse(user));
    }

    @PutMapping("/profile")
    public ResponseEntity<?> updateProfile(@RequestBody Map<String, String> updates) {
        User user = getCurrentUser();
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        if (updates.containsKey("email")) {
            user.setEmail(updates.get("email"));
        }
        if (updates.containsKey("phone")) {
            if (user.getProviderProfile() == null) user.setProviderProfile(new User.ProviderProfile());
            user.getProviderProfile().setPhone(updates.get("phone"));
        }
        userRepository.save(user);
        return ResponseEntity.ok(toProfileResponse(user));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout() {
        SecurityContextHolder.clearContext();
        return ResponseEntity.ok(Map.of("status", "logged_out"));
    }

    private User getCurrentUser() {
        var principal = SecurityContextHolder.getContext().getAuthentication();
        if (principal == null || !principal.isAuthenticated() || principal.getPrincipal() instanceof String) {
            return null;
        }
        var userDetails = (UserDetails) principal.getPrincipal();
        return userRepository.findByUsername(userDetails.getUsername()).orElse(null);
    }

    private ProfileResponse toProfileResponse(User user) {
        UserDto provider = null;
        UserDto volunteer = null;
        if (user.getProviderProfile() != null) {
            provider = new UserDto(user.getProviderProfile().getOrganizationName(),
                    user.getProviderProfile().getContactPerson(),
                    user.getProviderProfile().getPhone(),
                    user.getProviderProfile().getAddress(),
                    user.getProviderProfile().getVerificationStatus(),
                    user.getProviderProfile().isActive());
        }
        if (user.getVolunteerProfile() != null) {
            volunteer = new UserDto(
                    user.getVolunteerProfile().getSkills(),
                    null,
                    user.getVolunteerProfile().getPhone(),
                    null,
                    user.getVolunteerProfile().getStatus(),
                    false);
        }
        return new ProfileResponse(user.getId(), user.getUsername(), user.getEmail(),
                user.getRoles().get(0).name(), user.getVerificationStatus(), user.isVerified(), provider, volunteer);
    }

}
