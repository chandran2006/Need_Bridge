package com.needbridge.backend.service;

import com.needbridge.backend.dto.RequestDtos.RequirementDto;
import com.needbridge.backend.dto.RequestDtos.UpdateRequestRequest;
import com.needbridge.backend.model.Fulfilment;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.repository.FulfilmentRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RequestServiceTest {

    @Mock RequestRepository requestRepository;
    @Mock UserRepository userRepository;
    @Mock FulfilmentRepository fulfilmentRepository;
    @Mock PriorityAssessmentService priorityAssessmentService;
    @Mock DuplicateDetectionService duplicateDetectionService;
    @Mock AIServiceClient aiServiceClient;

    @InjectMocks RequestService service;

    @Test
    void updateRequestPreservesRequirementIdAndFulfilledQuantity() {
        Request existing = new Request();
        existing.setId("req-1");
        Requirement r = new Requirement();
        r.setId("item-1");
        r.setCategory("Food");
        r.setRequiredQuantity(10);
        r.setFulfilledQuantity(4);
        existing.setRequirements(new ArrayList<>(List.of(r)));

        when(requestRepository.findById("req-1")).thenReturn(Optional.of(existing));
        when(requestRepository.save(any(Request.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateRequestRequest update = new UpdateRequestRequest();
        RequirementDto dto = new RequirementDto();
        dto.setId("item-1");
        dto.setCategory("Food");
        dto.setItemName("Rice");
        dto.setRequiredQuantity(20);
        dto.setUnit("kg");
        update.setRequirements(List.of(dto));

        Request result = service.updateRequest("req-1", update);

        assertEquals("item-1", result.getRequirements().get(0).getId());
        assertEquals(20, result.getRequirements().get(0).getRequiredQuantity());
        assertEquals(4, result.getRequirements().get(0).getFulfilledQuantity());
    }

    @Test
    void updateRequestRejectsUnknownRequirementId() {
        Request existing = new Request();
        existing.setId("req-1");
        existing.setRequirements(new ArrayList<>());
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(existing));

        UpdateRequestRequest update = new UpdateRequestRequest();
        RequirementDto dto = new RequirementDto();
        dto.setId("missing-item");
        dto.setCategory("Food");
        dto.setRequiredQuantity(5);
        dto.setUnit("kg");
        update.setRequirements(List.of(dto));

        assertThrows(RuntimeException.class, () -> service.updateRequest("req-1", update));
    }

    @Test
    void unfulfilledQuantityCountsOnlyVerifiedDeliveries() {
        Request request = new Request();
        request.setId("req-1");
        request.setStatus(Request.RequestStatus.ACTIVE);
        request.setUpdatedAt(Instant.now());
        Requirement r = new Requirement();
        r.setId("item-1");
        r.setCategory("Food");
        r.setItemName("Rice");
        r.setRequiredQuantity(20);
        request.setRequirements(List.of(r));

        when(requestRepository.findOpenRequests()).thenReturn(List.of(request));

        Fulfilment delivered = new Fulfilment();
        delivered.setStatus(Fulfilment.FulfilmentStatus.DELIVERED);
        delivered.setDeliveredQuantity(10);
        Fulfilment pending = new Fulfilment();
        pending.setStatus(Fulfilment.FulfilmentStatus.PENDING_DELIVERY);
        pending.setDeliveredQuantity(5);
        Fulfilment disputed = new Fulfilment();
        disputed.setStatus(Fulfilment.FulfilmentStatus.DISPUTED);
        disputed.setDeliveredQuantity(3);

        when(fulfilmentRepository.findByRequestIdAndRequirementId("req-1", "item-1"))
                .thenReturn(List.of(delivered, pending, disputed));

        var result = service.findUnfulfilledRequests();

        assertEquals(1, result.size());
        assertEquals(10, result.get(0).getUnfulfilledQuantity());
    }

    @Test
    void multipleProvidersCanPartiallyFulfilOneRequirement() {
        Request request = new Request();
        request.setId("req-1");
        request.setStatus(Request.RequestStatus.ACTIVE);
        request.setUpdatedAt(Instant.now());
        Requirement r = new Requirement();
        r.setId("item-1");
        r.setCategory("Food");
        r.setItemName("Rice");
        r.setRequiredQuantity(20);
        request.setRequirements(List.of(r));

        when(requestRepository.findOpenRequests()).thenReturn(List.of(request));

        Fulfilment providerA = new Fulfilment();
        providerA.setStatus(Fulfilment.FulfilmentStatus.DELIVERED);
        providerA.setDeliveredQuantity(8);
        Fulfilment providerB = new Fulfilment();
        providerB.setStatus(Fulfilment.FulfilmentStatus.CONFIRMED);
        providerB.setDeliveredQuantity(7);

        when(fulfilmentRepository.findByRequestIdAndRequirementId("req-1", "item-1"))
                .thenReturn(List.of(providerA, providerB));

        var result = service.findUnfulfilledRequests();

        assertEquals(1, result.size());
        assertEquals(5, result.get(0).getUnfulfilledQuantity());
    }
}
