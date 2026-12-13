package com.needbridge.backend.controller;

import com.needbridge.backend.dto.AuthDtos.RegisterRequest;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.AdminAuthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock AuthenticationManager authenticationManager;
    @Mock AdminAuthService adminAuthService;

    @InjectMocks AuthController authController;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void publicRegistrationCannotCreateAdmin() {
        RegisterRequest request = new RegisterRequest("admin2", "password123", "admin2@example.com", "ADMIN");

        ResponseEntity<?> response = authController.register(request);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void publicRegistrationFallsBackToRequesterForUnknownRole() {
        RegisterRequest request = new RegisterRequest("newuser", "password123", "new@example.com", "SUPERUSER");
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("bcrypt-hash");
        when(jwtService.generateToken(any(User.class))).thenReturn("token");

        ResponseEntity<?> response = authController.register(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(userRepository).save(argThat(saved -> saved.getRoles().equals(List.of(Role.REQUESTER))));
    }

    @Test
    void profileUpdateCannotPromoteUserToAdmin() {
        User requester = User.builder()
                .id("u-1")
                .username("tester3")
                .email("tester3@example.com")
                .roles(List.of(Role.REQUESTER))
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(requester, null, requester.getAuthorities()));
        when(userRepository.findByUsername("tester3")).thenReturn(Optional.of(requester));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authController.updateProfile(Map.of("email", "new@example.com", "role", "ADMIN", "roles", "ADMIN"));

        assertEquals(List.of(Role.REQUESTER), requester.getRoles());
        assertEquals("new@example.com", requester.getEmail());
    }
}
