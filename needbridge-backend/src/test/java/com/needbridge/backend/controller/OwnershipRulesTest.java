package com.needbridge.backend.controller;

import com.needbridge.backend.dto.FulfilmentDtos.FulfilmentResponse;
import com.needbridge.backend.dto.MatchingDtos.AllocationRequest;
import com.needbridge.backend.dto.MatchingDtos.AllocationResponse;
import com.needbridge.backend.dto.ResourceDtos.ResourceResponse;
import com.needbridge.backend.model.Allocation;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Resource;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.AllocationRepository;
import com.needbridge.backend.repository.AuditLogRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.ResourceRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.AuditLogService;
import com.needbridge.backend.service.DuplicateDetectionService;
import com.needbridge.backend.service.FulfilmentService;
import com.needbridge.backend.service.PriorityAssessmentService;
import com.needbridge.backend.service.RequestService;
import com.needbridge.backend.service.ResourceMatchingService;
import com.needbridge.backend.service.ResourceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The ownership rules that the dashboards depend on. Each test proves that the
 * backend, not the browser, decides who may read or change an allocation, a
 * resource, a fulfilment record and a request.
 */
@ExtendWith(MockitoExtension.class)
class OwnershipRulesTest {

    @Mock ResourceMatchingService matchingService;
    @Mock ResourceService resourceService;
    @Mock FulfilmentService fulfilmentService;
    @Mock RequestService requestService;
    @Mock PriorityAssessmentService priorityAssessmentService;
    @Mock DuplicateDetectionService duplicateDetectionService;
    @Mock AuditLogService auditLogService;
    @Mock UserRepository userRepository;
    @Mock RequestRepository requestRepository;
    @Mock ResourceRepository resourceRepository;
    @Mock AllocationRepository allocationRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock JwtService jwtService;

    @InjectMocks AllocationController allocationController;
    @InjectMocks MatchingController matchingController;
    @InjectMocks ResourceController resourceController;
    @InjectMocks FulfilmentController fulfilmentController;
    @InjectMocks RequestController requestController;

    private User user(String id, Role... roles) {
        return User.builder().id(id).username(id).roles(List.of(roles)).build();
    }

    private User activeProvider(String id) {
        User.ProviderProfile profile = new User.ProviderProfile();
        profile.setActive(true);
        profile.setVerificationStatus("VERIFIED");
        return User.builder()
                .id(id)
                .username(id)
                .roles(List.of(Role.RESOURCE_PROVIDER))
                .providerProfile(profile)
                .build();
    }

    private Authentication auth(String username) {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn(username);
        return authentication;
    }

    private AllocationResponse allocation(String providerId, String volunteerId) {
        return AllocationResponse.builder()
                .id("a-1")
                .requestId("r-1")
                .providerId(providerId)
                .volunteerId(volunteerId)
                .status("PENDING")
                .build();
    }

    // --- Allocation read rule -------------------------------------------------

    @Test
    void allocationIsReadableByAdminProviderVolunteerAndRequester() {
        when(matchingService.getAllocation("a-1")).thenReturn(allocation("p-1", "v-1"));
        when(requestRepository.findById("r-1"))
                .thenReturn(Optional.of(Request.builder().id("r-1").requesterId("q-1").build()));
        when(userRepository.findByUsername("p-1")).thenReturn(Optional.of(user("p-1", Role.RESOURCE_PROVIDER)));
        when(userRepository.findByUsername("v-1")).thenReturn(Optional.of(user("v-1", Role.VOLUNTEER)));
        when(userRepository.findByUsername("q-1")).thenReturn(Optional.of(user("q-1", Role.REQUESTER)));
        when(userRepository.findByUsername("admin-1")).thenReturn(Optional.of(user("admin-1", Role.ADMIN)));

        assertEquals(HttpStatus.OK, allocationController.getAllocation("a-1", auth("p-1")).getStatusCode());
        assertEquals(HttpStatus.OK, allocationController.getAllocation("a-1", auth("v-1")).getStatusCode());
        assertEquals(HttpStatus.OK, allocationController.getAllocation("a-1", auth("q-1")).getStatusCode());
        assertEquals(HttpStatus.OK, allocationController.getAllocation("a-1", auth("admin-1")).getStatusCode());
    }

    @Test
    void allocationIsHiddenFromOtherUsers() {
        when(matchingService.getAllocation("a-1")).thenReturn(allocation("p-1", "v-1"));
        when(requestRepository.findById("r-1"))
                .thenReturn(Optional.of(Request.builder().id("r-1").requesterId("q-1").build()));
        when(userRepository.findByUsername("x-1")).thenReturn(Optional.of(user("x-1", Role.REQUESTER)));

        assertEquals(HttpStatus.FORBIDDEN,
                allocationController.getAllocation("a-1", auth("x-1")).getStatusCode());
    }

    // --- Accept rule ----------------------------------------------------------

    @Test
    void volunteerAcceptsForThemselvesOnly() {
        when(userRepository.findByUsername("v-9")).thenReturn(Optional.of(user("v-9", Role.VOLUNTEER)));
        when(matchingService.getAllocation("a-1")).thenReturn(allocation("p-1", null));
        when(matchingService.acceptAllocation("a-1", "v-9")).thenReturn(allocation("p-1", "v-9"));

        ResponseEntity<?> response = allocationController.acceptAllocation(
                "a-1", Map.of("volunteerId", "v-other"), auth("v-9"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(matchingService).acceptAllocation("a-1", "v-9");
    }

    @Test
    void volunteerCannotTakeADeliveryAssignedToAnotherVolunteer() {
        when(userRepository.findByUsername("v-9")).thenReturn(Optional.of(user("v-9", Role.VOLUNTEER)));
        when(matchingService.getAllocation("a-1")).thenReturn(allocation("p-1", "v-2"));

        ResponseEntity<?> response = allocationController.acceptAllocation("a-1", null, auth("v-9"));

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verify(matchingService, never()).acceptAllocation(any(), any());
    }

    // --- Dispatch and complete rules -----------------------------------------

    @Test
    void dispatchRejectsAVolunteerWhoIsNotAssigned() {
        when(userRepository.findByUsername("v-9")).thenReturn(Optional.of(user("v-9", Role.VOLUNTEER)));
        when(matchingService.getAllocation("a-1")).thenReturn(allocation("p-1", "v-2"));

        assertEquals(HttpStatus.FORBIDDEN,
                allocationController.dispatchAllocation("a-1", auth("v-9")).getStatusCode());
        verify(matchingService, never()).dispatchAllocation(any());
    }

    @Test
    void dispatchIsAllowedForTheAssignedVolunteer() {
        when(userRepository.findByUsername("v-1")).thenReturn(Optional.of(user("v-1", Role.VOLUNTEER)));
        when(matchingService.getAllocation("a-1")).thenReturn(allocation("p-1", "v-1"));
        when(matchingService.dispatchAllocation("a-1")).thenReturn(allocation("p-1", "v-1"));

        assertEquals(HttpStatus.OK,
                allocationController.dispatchAllocation("a-1", auth("v-1")).getStatusCode());
    }

    @Test
    void completeRejectsAVolunteerWhoIsNotAssigned() {
        when(userRepository.findByUsername("v-9")).thenReturn(Optional.of(user("v-9", Role.VOLUNTEER)));
        when(matchingService.getAllocation("a-1")).thenReturn(allocation("p-1", "v-2"));

        assertEquals(HttpStatus.FORBIDDEN,
                allocationController.completeAllocation("a-1", auth("v-9")).getStatusCode());
        verify(matchingService, never()).completeAllocation(any());
    }

    @Test
    void completeIsAllowedForTheAssignedVolunteer() {
        when(userRepository.findByUsername("v-1")).thenReturn(Optional.of(user("v-1", Role.VOLUNTEER)));
        when(matchingService.getAllocation("a-1")).thenReturn(allocation("p-1", "v-1"));
        when(matchingService.completeAllocation("a-1")).thenReturn(allocation("p-1", "v-1"));

        assertEquals(HttpStatus.OK,
                allocationController.completeAllocation("a-1", auth("v-1")).getStatusCode());
    }

    // --- Allocation list rule -------------------------------------------------

    @Test
    void volunteerAllocationListNeedsNoProviderProfile() {
        User volunteer = user("v-1", Role.VOLUNTEER);
        when(userRepository.findByUsername("v-1")).thenReturn(Optional.of(volunteer));
        when(matchingService.getAllocationsForUser(volunteer, 0, 20))
                .thenReturn(new PageImpl<>(List.of(allocation("p-1", "v-1"))));

        ResponseEntity<?> response = allocationController.getMyAllocations(auth("v-1"), 0, 20);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        Map<?, ?> body = (Map<?, ?>) response.getBody();
        assertNotNull(body);
        assertEquals(1, ((List<?>) body.get("content")).size());
    }

    @Test
    void providerAllocationListRejectsAProviderWithoutActiveProfile() {
        when(userRepository.findByUsername("p-1"))
                .thenReturn(Optional.of(user("p-1", Role.RESOURCE_PROVIDER)));

        assertEquals(HttpStatus.NOT_FOUND,
                matchingController.getProviderAllocations(auth("p-1"), 0, 20).getStatusCode());
    }

    @Test
    void providerAllocationListReturnsOwnStock() {
        when(userRepository.findByUsername("p-1")).thenReturn(Optional.of(activeProvider("p-1")));
        when(matchingService.getProviderAllocations("p-1", 0, 20))
                .thenReturn(new PageImpl<>(List.of(allocation("p-1", null))));

        assertEquals(HttpStatus.OK,
                matchingController.getProviderAllocations(auth("p-1"), 0, 20).getStatusCode());
    }

    // --- Allocation create rule ----------------------------------------------

    @Test
    void providerCannotAllocateAnotherProvidersStock() {
        when(userRepository.findByUsername("p-1")).thenReturn(Optional.of(activeProvider("p-1")));
        when(resourceRepository.findById("res-2"))
                .thenReturn(Optional.of(Resource.builder().id("res-2").providerId("p-2").build()));

        AllocationRequest request = new AllocationRequest();
        request.setResourceId("res-2");
        request.setRequestId("r-1");
        request.setRequirementId("req-1");
        request.setQuantity(5);

        assertEquals(HttpStatus.FORBIDDEN,
                matchingController.createAllocation(request, auth("p-1")).getStatusCode());
        verify(matchingService, never()).createAllocation(any());
    }

    @Test
    void providerCanAllocateOwnStock() {
        when(userRepository.findByUsername("p-1")).thenReturn(Optional.of(activeProvider("p-1")));
        when(resourceRepository.findById("res-1"))
                .thenReturn(Optional.of(Resource.builder().id("res-1").providerId("p-1").build()));
        when(matchingService.createAllocation(any())).thenReturn(allocation("p-1", null));

        AllocationRequest request = new AllocationRequest();
        request.setResourceId("res-1");
        request.setRequestId("r-1");
        request.setRequirementId("req-1");
        request.setQuantity(5);

        assertEquals(HttpStatus.OK,
                matchingController.createAllocation(request, auth("p-1")).getStatusCode());
    }

    // --- Resource rules -------------------------------------------------------

    @Test
    void providerCannotChangeAnotherProvidersAvailability() {
        when(userRepository.findByUsername("p-1")).thenReturn(Optional.of(activeProvider("p-1")));
        when(resourceService.findById("res-2"))
                .thenReturn(ResourceResponse.builder().id("res-2").providerId("p-2").build());

        assertEquals(HttpStatus.FORBIDDEN,
                resourceController.updateAvailability("res-2", Map.of("status", "RESERVED"), auth("p-1"))
                        .getStatusCode());
        verify(resourceService, never()).updateAvailability(any(), any());
    }

    @Test
    void providerCanChangeOwnAvailability() {
        when(userRepository.findByUsername("p-1")).thenReturn(Optional.of(activeProvider("p-1")));
        when(resourceService.findById("res-1"))
                .thenReturn(ResourceResponse.builder().id("res-1").providerId("p-1").build());
        when(resourceService.updateAvailability("res-1", "RESERVED"))
                .thenReturn(ResourceResponse.builder().id("res-1").providerId("p-1").status("RESERVED").build());

        assertEquals(HttpStatus.OK,
                resourceController.updateAvailability("res-1", Map.of("status", "RESERVED"), auth("p-1"))
                        .getStatusCode());
    }

    @Test
    void inactiveProviderCannotAddStock() {
        when(userRepository.findByUsername("p-1"))
                .thenReturn(Optional.of(user("p-1", Role.RESOURCE_PROVIDER)));

        assertEquals(HttpStatus.FORBIDDEN,
                resourceController.createResource(new com.needbridge.backend.dto.ResourceDtos.CreateResourceRequest(),
                        auth("p-1")).getStatusCode());
        verify(resourceService, never()).createResource(any(), any());
    }

    // --- Fulfilment rules -----------------------------------------------------

    @Test
    void fulfilmentIsReadableByOwnerProviderAndAdminOnly() {
        FulfilmentResponse fulfilment = FulfilmentResponse.builder()
                .id("f-1").requestId("r-1").providerId("p-1").build();
        when(fulfilmentService.getById("f-1")).thenReturn(fulfilment);
        when(requestRepository.findById("r-1"))
                .thenReturn(Optional.of(Request.builder().id("r-1").requesterId("q-1").build()));
        when(userRepository.findByUsername("p-1")).thenReturn(Optional.of(user("p-1", Role.RESOURCE_PROVIDER)));
        when(userRepository.findByUsername("q-1")).thenReturn(Optional.of(user("q-1", Role.REQUESTER)));
        when(userRepository.findByUsername("admin-1")).thenReturn(Optional.of(user("admin-1", Role.ADMIN)));
        when(userRepository.findByUsername("x-1")).thenReturn(Optional.of(user("x-1", Role.REQUESTER)));

        assertEquals(HttpStatus.OK, fulfilmentController.getFulfilmentById("f-1", auth("p-1")).getStatusCode());
        assertEquals(HttpStatus.OK, fulfilmentController.getFulfilmentById("f-1", auth("q-1")).getStatusCode());
        assertEquals(HttpStatus.OK, fulfilmentController.getFulfilmentById("f-1", auth("admin-1")).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, fulfilmentController.getFulfilmentById("f-1", auth("x-1")).getStatusCode());
    }

    @Test
    void fulfilmentListShowsAProviderOnlyItsOwnRecords() {
        FulfilmentResponse mine = FulfilmentResponse.builder()
                .id("f-1").requestId("r-1").providerId("p-1").build();
        when(fulfilmentService.getByRequestId("r-1", 0, 20))
                .thenReturn(new PageImpl<>(List.of(mine)));
        when(requestRepository.findById("r-1"))
                .thenReturn(Optional.of(Request.builder().id("r-1").requesterId("q-1").build()));
        when(userRepository.findByUsername("p-1")).thenReturn(Optional.of(user("p-1", Role.RESOURCE_PROVIDER)));
        when(userRepository.findByUsername("x-1")).thenReturn(Optional.of(user("x-1", Role.REQUESTER)));

        assertEquals(HttpStatus.OK,
                fulfilmentController.getFulfilments(auth("p-1"), "r-1", 0, 20).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN,
                fulfilmentController.getFulfilments(auth("x-1"), "r-1", 0, 20).getStatusCode());
    }

    // --- Request read rule ----------------------------------------------------

    @Test
    void requestIsReadableByTheAllocationParty() {
        when(requestService.findById("r-1"))
                .thenReturn(Request.builder().id("r-1").requesterId("q-1").status(Request.RequestStatus.ACTIVE).build());
        when(userRepository.findByUsername("p-1")).thenReturn(Optional.of(user("p-1", Role.RESOURCE_PROVIDER)));
        when(allocationRepository.findByRequestId(eq("r-1"), any()))
                .thenReturn(new PageImpl<>(List.of(Allocation.builder().id("a-1").providerId("p-1").build())))
                .thenReturn(new PageImpl<>(List.of()));

        assertEquals(HttpStatus.OK, requestController.getRequest("r-1", auth("p-1")).getStatusCode());

        when(userRepository.findByUsername("x-1")).thenReturn(Optional.of(user("x-1", Role.REQUESTER)));
        assertEquals(HttpStatus.FORBIDDEN, requestController.getRequest("r-1", auth("x-1")).getStatusCode());
    }
}
