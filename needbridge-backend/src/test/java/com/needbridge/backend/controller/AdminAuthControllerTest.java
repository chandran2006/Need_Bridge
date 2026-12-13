package com.needbridge.backend.controller;

import com.needbridge.backend.dto.AuthDtos.AdminLoginRequest;
import com.needbridge.backend.dto.AuthDtos.AdminRegisterRequest;
import com.needbridge.backend.dto.AuthDtos.AuthResponse;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.AuditLogRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.AdminRateLimiter;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.AdminAuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminAuthControllerTest {

    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock AuditLogRepository auditLogRepository;
    @Mock org.springframework.security.authentication.AuthenticationManager authenticationManager;

    AdminAuthService adminAuthService;
    AdminAuthController adminAuthController;

    private static final String SIGNUP_KEY = "Admin123";

    @BeforeEach
    void setUp() {
        adminAuthService = new AdminAuthService(
                userRepository, passwordEncoder, jwtService, authenticationManager, auditLogRepository);
        ReflectionTestUtils.setField(adminAuthService, "adminSignupKey", SIGNUP_KEY);
        adminAuthController = new AdminAuthController(adminAuthService, new AdminRateLimiter());
    }

    private User adminUser() {
        return User.builder()
                .id("admin-1")
                .username("admin-needbridge")
                .email("admin@needbridge.local")
                .roles(List.of(Role.ADMIN))
                .verificationStatus("VERIFIED")
                .verified(true)
                .build();
    }

    private User requesterUser() {
        return User.builder()
                .id("user-1")
                .username("tester3")
                .email("tester3@example.com")
                .roles(List.of(Role.REQUESTER))
                .build();
    }

    private MockHttpServletRequest http(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(ip);
        return request;
    }

    @Test
    void adminLoginSucceedsWithCorrectPassword() {
        when(userRepository.findByEmail("admin@needbridge.local")).thenReturn(Optional.of(adminUser()));
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken("admin-needbridge", null, List.of()));
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token");

        ResponseEntity<?> response = adminAuthController.login(
                new AdminLoginRequest("admin@needbridge.local", "Admin2026"), http("10.0.0.1"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        AuthResponse body = (AuthResponse) response.getBody();
        assertNotNull(body);
        assertEquals("jwt-token", body.token());
        assertEquals("ADMIN", body.role());
        verify(auditLogRepository).save(any());
    }

    @Test
    void adminLoginRejectsWrongPassword() {
        when(userRepository.findByEmail("admin@needbridge.local")).thenReturn(Optional.of(adminUser()));
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        com.needbridge.backend.security.AdminAuthException exception =
                assertThrows(com.needbridge.backend.security.AdminAuthException.class,
                        () -> adminAuthController.login(
                                new AdminLoginRequest("admin@needbridge.local", "wrong-password"), http("10.0.0.2")));

        assertEquals(401, exception.getStatus());
    }

    @Test
    void adminLoginRejectsUnknownEmailWithSameMessage() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        com.needbridge.backend.security.AdminAuthException exception =
                assertThrows(com.needbridge.backend.security.AdminAuthException.class,
                        () -> adminAuthController.login(
                                new AdminLoginRequest("nobody@example.com", "Admin2026"), http("10.0.0.3")));

        assertEquals(401, exception.getStatus());
        assertEquals("Invalid email or password", exception.getMessage());
    }

    @Test
    void adminLoginRejectsNonAdminAccount() {
        when(userRepository.findByEmail("tester3@example.com")).thenReturn(Optional.of(requesterUser()));
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken("tester3", null, List.of()));

        com.needbridge.backend.security.AdminAuthException exception =
                assertThrows(com.needbridge.backend.security.AdminAuthException.class,
                        () -> adminAuthController.login(
                                new AdminLoginRequest("tester3@example.com", "TesterPass123!"), http("10.0.0.4")));

        assertEquals(403, exception.getStatus());
        assertTrue(exception.getMessage().contains("not an administrator"));
    }

    @Test
    void firstAdminRegistrationRejectsInvalidKey() {
        AdminRegisterRequest request = new AdminRegisterRequest(
                "admin2", "StrongPass123", "admin2@example.com", "wrong-key");

        assertThrows(com.needbridge.backend.security.AdminAuthException.class,
                () -> adminAuthService.registerFirstAdmin(
                        request.username(), request.email(), request.password(), request.adminSecretKey()));
        verify(userRepository, never()).save(any());
    }

    @Test
    void firstAdminRegistrationFailsWhenKeyIsNotConfigured() {
        ReflectionTestUtils.setField(adminAuthService, "adminSignupKey", "");

        com.needbridge.backend.security.AdminAuthException exception =
                assertThrows(com.needbridge.backend.security.AdminAuthException.class,
                        () -> adminAuthService.registerFirstAdmin(
                                "admin2", "admin2@example.com", "StrongPass123", "Admin123"));

        assertEquals(503, exception.getStatus());
        verify(userRepository, never()).save(any());
    }

    @Test
    void firstAdminRegistrationSucceedsWithValidKey() {
        when(userRepository.countByRolesContaining(Role.ADMIN)).thenReturn(0L);
        when(userRepository.existsByUsername("admin2")).thenReturn(false);
        when(userRepository.existsByEmail("admin2@example.com")).thenReturn(false);
        when(passwordEncoder.encode("StrongPass123")).thenReturn("bcrypt-hash");
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token");

        ResponseEntity<?> response = adminAuthController.register(
                new AdminRegisterRequest("admin2", "StrongPass123", "admin2@example.com", SIGNUP_KEY),
                http("10.0.0.5"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(userRepository).save(argThat(saved -> saved.getRoles().contains(Role.ADMIN)
                && "bcrypt-hash".equals(saved.getPassword())));
    }

    @Test
    void duplicateAdminRegistrationIsRejectedWhenAdminExists() {
        when(userRepository.countByRolesContaining(Role.ADMIN)).thenReturn(1L);

        com.needbridge.backend.security.AdminAuthException exception =
                assertThrows(com.needbridge.backend.security.AdminAuthException.class,
                        () -> adminAuthService.registerFirstAdmin(
                                "admin2", "admin2@example.com", "StrongPass123", SIGNUP_KEY));

        assertEquals(409, exception.getStatus());
        verify(userRepository, never()).save(any());
    }

    @Test
    void adminLoginIsRateLimited() {
        when(userRepository.findByEmail("admin@needbridge.local")).thenReturn(Optional.of(adminUser()));
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken("admin-needbridge", null, List.of()));
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token");

        MockHttpServletRequest request = http("10.9.9.9");
        for (int i = 0; i < 10; i++) {
            adminAuthController.login(new AdminLoginRequest("admin@needbridge.local", "Admin2026"), request);
        }

        ResponseEntity<?> blocked = adminAuthController.login(
                new AdminLoginRequest("admin@needbridge.local", "Admin2026"), request);

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatusCode());
    }
}
