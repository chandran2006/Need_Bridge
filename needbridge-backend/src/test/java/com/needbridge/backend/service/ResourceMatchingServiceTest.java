package com.needbridge.backend.service;

import com.needbridge.backend.dto.MatchingDtos.AllocationRequest;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.model.Resource;
import com.needbridge.backend.repository.AllocationRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.ResourceRepository;
import com.needbridge.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResourceMatchingServiceTest {

    @Mock ResourceRepository resourceRepository;
    @Mock AllocationRepository allocationRepository;
    @Mock RequestRepository requestRepository;
    @Mock UserRepository userRepository;
    @Mock SimpMessagingTemplate messagingTemplate;
    @Mock MongoTemplate mongoTemplate;
    @Mock com.needbridge.backend.realtime.RealtimePublisher realtimePublisher;
    @Mock com.needbridge.backend.service.notification.NotificationService notificationService;

    @InjectMocks ResourceMatchingService service;

    private Request requestWithRequirement() {
        Request request = new Request();
        request.setId("req-1");
        request.setCategory("Food");
        Requirement r = new Requirement();
        r.setId("item-1");
        r.setCategory("Food");
        r.setItemName("Rice");
        r.setRequiredQuantity(10);
        r.setUnit("kg");
        request.setRequirements(List.of(r));
        return request;
    }

    private Resource resource(String id, int available, String category, String unit) {
        Resource resource = new Resource();
        resource.setId(id);
        resource.setProviderId("prov-1");
        resource.setCategory(category);
        resource.setItemName("Rice");
        resource.setAvailableQuantity(available);
        resource.setUnit(unit);
        resource.setVerified(true);
        resource.setStatus(Resource.ResourceAvailability.AVAILABLE);
        return resource;
    }

    @Test
    void matchingUsesActualRequirementId() {
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(requestWithRequirement()));
        when(resourceRepository.findAvailableByCategory(eq("Food"), any()))
                .thenReturn(new PageImpl<>(List.of(resource("res-1", 6, "Food", "kg"))));

        var result = service.matchResources("req-1", "item-1");

        assertEquals("item-1", result.getRequirementId());
        assertEquals(1, result.getCandidates().size());
        assertEquals("res-1", result.getCandidates().get(0).getResourceId());
    }

    @Test
    void matchingRejectsUnknownRequirementId() {
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(requestWithRequirement()));

        var result = service.matchResources("req-1", "missing");

        assertTrue(result.getCandidates().isEmpty());
        assertEquals("Requirement not found", result.getExplanation());
    }

    @Test
    void partialCandidateIsIncluded() {
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(requestWithRequirement()));
        when(resourceRepository.findAvailableByCategory(eq("Food"), any()))
                .thenReturn(new PageImpl<>(List.of(resource("res-1", 4, "Food", "kg"))));

        var result = service.matchResources("req-1", "item-1");

        assertEquals(1, result.getCandidates().size());
        assertTrue(result.getCandidates().get(0).getMatchReason().contains("partial"));
    }

    @Test
    void allocationIsRejectedWhenAtomicReservationFails() {
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(requestWithRequirement()));
        when(resourceRepository.findById("res-1")).thenReturn(Optional.of(resource("res-1", 5, "Food", "kg")));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Resource.class)))
                .thenReturn(null);

        AllocationRequest ar = new AllocationRequest();
        ar.setRequestId("req-1");
        ar.setRequirementId("item-1");
        ar.setResourceId("res-1");
        ar.setQuantity(10);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.createAllocation(ar));
        assertTrue(ex.getMessage().contains("Insufficient"));
    }

    @Test
    void allocationRejectsCategoryMismatch() {
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(requestWithRequirement()));
        when(resourceRepository.findById("res-1")).thenReturn(Optional.of(resource("res-1", 50, "Water", "litre")));

        AllocationRequest ar = new AllocationRequest();
        ar.setRequestId("req-1");
        ar.setRequirementId("item-1");
        ar.setResourceId("res-1");
        ar.setQuantity(5);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.createAllocation(ar));
        assertTrue(ex.getMessage().contains("category"));
    }

    @Test
    void allocationRejectsUnknownRequirement() {
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(requestWithRequirement()));

        AllocationRequest ar = new AllocationRequest();
        ar.setRequestId("req-1");
        ar.setRequirementId("missing");
        ar.setResourceId("res-1");
        ar.setQuantity(5);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.createAllocation(ar));
        assertTrue(ex.getMessage().contains("Requirement not found"));
    }
}
