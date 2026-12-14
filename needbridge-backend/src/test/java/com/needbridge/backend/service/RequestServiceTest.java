package com.needbridge.backend.service;

import com.needbridge.backend.dto.RequestDtos.RequirementDto;
import com.needbridge.backend.dto.RequestDtos.UpdateRequestRequest;
import com.needbridge.backend.model.Fulfilment;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.repository.FulfilmentRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.model.User;
import com.needbridge.backend.realtime.RealtimePublisher;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.service.notification.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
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
    @Mock RealtimePublisher realtimePublisher;
    @Mock NotificationService notificationService;

    @InjectMocks RequestService service;

    private Request activeRequest() {
        Request request = new Request();
        request.setId("req-1");
        request.setRequesterId("user-1");
        request.setTitle("Food for 25 families");
        request.setCategory("Food");
        request.setLocationDescription("Hosur");
        request.setStatus(Request.RequestStatus.ACTIVE);
        request.setUpdatedAt(Instant.now());
        request.setRequirements(List.of());
        return request;
    }

    @Test
    void cancelPublishesRequestCancelledOnlyAfterTheSave() {
        Request request = activeRequest();
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(request));
        when(requestRepository.save(any(Request.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById("user-1"))
                .thenReturn(Optional.of(User.builder().id("user-1").username("requester").build()));

        service.updateStatus("req-1", "CANCELLED");

        InOrder order = inOrder(requestRepository, realtimePublisher);
        order.verify(requestRepository).save(any(Request.class));
        order.verify(realtimePublisher).toAdmin(eq("REQUEST_CANCELLED"), eq("req-1"), eq("CANCELLED"), any());
        verify(realtimePublisher).toUser(eq("requester"), eq("REQUEST_CANCELLED"), eq("req-1"), eq("CANCELLED"), any());
    }

    @Test
    void failedCancelSavePublishesNothing() {
        Request request = activeRequest();
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(request));
        when(requestRepository.save(any(Request.class))).thenThrow(new RuntimeException("write failed"));

        assertThrows(RuntimeException.class, () -> service.updateStatus("req-1", "CANCELLED"));

        verifyNoInteractions(realtimePublisher);
    }

    @Test
    void statusChangePublishesRequestUpdatedAfterSave() {
        Request request = activeRequest();
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(request));
        when(requestRepository.save(any(Request.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById("user-1"))
                .thenReturn(Optional.of(User.builder().id("user-1").username("requester").build()));

        service.updateStatus("req-1", "IN_PROGRESS");

        InOrder order = inOrder(requestRepository, realtimePublisher);
        order.verify(requestRepository).save(any(Request.class));
        order.verify(realtimePublisher).toAdmin(eq("REQUEST_UPDATED"), eq("req-1"), eq("IN_PROGRESS"), any());
    }

    @Test
    void editedRequestPublishesAfterSave() {
        Request request = activeRequest();
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(request));
        when(requestRepository.save(any(Request.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById("user-1"))
                .thenReturn(Optional.of(User.builder().id("user-1").username("requester").build()));

        UpdateRequestRequest update = new UpdateRequestRequest();
        update.setTitle("Food for 40 families");
        service.updateRequest("req-1", update);

        InOrder order = inOrder(requestRepository, realtimePublisher);
        order.verify(requestRepository).save(any(Request.class));
        order.verify(realtimePublisher).toAdmin(eq("REQUEST_UPDATED"), eq("req-1"), eq("ACTIVE"), any());
    }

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
