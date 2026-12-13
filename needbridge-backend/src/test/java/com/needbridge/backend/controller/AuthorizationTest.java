package com.needbridge.backend.controller;

import com.needbridge.backend.dto.MatchingDtos.AllocationRejectRequest;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.AdminService;
import com.needbridge.backend.service.EscalationService;
import com.needbridge.backend.service.ResourceMatchingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthorizationTest {

    @Mock AdminService adminService;
    @Mock EscalationService escalationService;
    @Mock RequestRepository requestRepository;
    @Mock UserRepository userRepository;
    @Mock JwtService jwtService;
    @Mock ResourceMatchingService matchingService;

    @InjectMocks AdminController adminController;
    @InjectMocks MatchingController matchingController;
    @InjectMocks AllocationController allocationController;

    private User userWithRole(Role role) {
        return User.builder().id("u-1").username("user").roles(List.of(role)).build();
    }

    private Authentication auth(String username) {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn(username);
        return authentication;
    }

    @Test
    void adminDashboardRejectsRequester() {
        when(userRepository.findByUsername("user")).thenReturn(Optional.of(userWithRole(Role.REQUESTER)));

        ResponseEntity<?> response = adminController.getDashboard(auth("user"));

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void adminDashboardAllowsAdmin() {
        when(userRepository.findByUsername("user")).thenReturn(Optional.of(userWithRole(Role.ADMIN)));
        when(adminService.getDashboardStats()).thenReturn(null);

        ResponseEntity<?> response = adminController.getDashboard(auth("user"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void providerAllocationsRejectVolunteer() {
        when(userRepository.findByUsername("user")).thenReturn(Optional.of(userWithRole(Role.VOLUNTEER)));

        ResponseEntity<?> response = matchingController.getProviderAllocations(auth("user"), 0, 20);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void providerAllocationsRejectRequester() {
        when(userRepository.findByUsername("user")).thenReturn(Optional.of(userWithRole(Role.REQUESTER)));

        ResponseEntity<?> response = matchingController.getProviderAllocations(auth("user"), 0, 20);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void rejectAllocationRejectsRequester() {
        when(userRepository.findByUsername("user")).thenReturn(Optional.of(userWithRole(Role.REQUESTER)));

        ResponseEntity<?> response = allocationController.rejectAllocation(
                "a-1", new AllocationRejectRequest(), auth("user"));

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }
}
