package com.needbridge.backend.controller;

import com.needbridge.backend.dto.AdminDtos.DashboardResponse;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtAuthenticationFilter;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.AdminService;
import com.needbridge.backend.service.EscalationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves that the Spring Security chain, not the frontend, protects the admin APIs.
 */
@WebMvcTest(controllers = AdminController.class)
@Import({com.needbridge.backend.config.SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminApiSecurityTest {

    @Autowired MockMvc mockMvc;

    @MockBean AdminService adminService;
    @MockBean EscalationService escalationService;
    @MockBean RequestRepository requestRepository;
    @MockBean UserRepository userRepository;
    @MockBean JwtService jwtService;

    @Test
    void unauthenticatedAdminApiAccessIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/admin/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "tester3", roles = {"REQUESTER"})
    void requesterCannotReachAdminApi() throws Exception {
        mockMvc.perform(get("/api/v1/admin/dashboard"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "demo.provider", roles = {"RESOURCE_PROVIDER"})
    void providerCannotReachAdminApi() throws Exception {
        mockMvc.perform(get("/api/v1/admin/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "demo.volunteer", roles = {"VOLUNTEER"})
    void volunteerCannotReachAdminApi() throws Exception {
        mockMvc.perform(get("/api/v1/admin/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin-needbridge", roles = {"ADMIN"})
    void adminCanReachAdminApi() throws Exception {
        when(userRepository.findByUsername("admin-needbridge"))
                .thenReturn(Optional.of(User.builder()
                        .id("admin-1")
                        .username("admin-needbridge")
                        .roles(List.of(Role.ADMIN))
                        .build()));
        when(adminService.getDashboardStats()).thenReturn(DashboardResponse.builder().build());

        mockMvc.perform(get("/api/v1/admin/dashboard"))
                .andExpect(status().isOk());
    }
}
