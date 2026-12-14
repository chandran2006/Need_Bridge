package com.needbridge.backend.service;

import com.needbridge.backend.dto.FulfilmentDtos.ConfirmFulfilmentRequest;
import com.needbridge.backend.model.Allocation;
import com.needbridge.backend.model.Fulfilment;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.model.Resource;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.AllocationRepository;
import com.needbridge.backend.repository.FulfilmentRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.ResourceRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.notification.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FulfilmentServiceTest {

    @Mock FulfilmentRepository fulfilmentRepository;
    @Mock AllocationRepository allocationRepository;
    @Mock RequestRepository requestRepository;
    @Mock UserRepository userRepository;
    @Mock ResourceRepository resourceRepository;
    @Mock JwtService jwtService;
    @Mock NotificationService notificationService;
    @Mock SimpMessagingTemplate messagingTemplate;
    @Mock com.needbridge.backend.realtime.RealtimePublisher realtimePublisher;

    @InjectMocks FulfilmentService service;

    @Test
    void confirmDeliveryUpdatesVerifiedDeliveredAndPartialStatus() {
        Fulfilment fulfilment = new Fulfilment();
        fulfilment.setId("f-1");
        fulfilment.setRequestId("req-1");
        fulfilment.setRequirementId("item-1");
        fulfilment.setAllocationId("alloc-1");
        fulfilment.setStatus(Fulfilment.FulfilmentStatus.PENDING_DELIVERY);

        when(fulfilmentRepository.findById("f-1")).thenReturn(Optional.of(fulfilment));
        when(userRepository.findByUsername("volunteer"))
                .thenReturn(Optional.of(User.builder().username("volunteer").build()));
        when(fulfilmentRepository.save(any(Fulfilment.class))).thenAnswer(inv -> inv.getArgument(0));

        Allocation allocation = new Allocation();
        allocation.setId("alloc-1");
        allocation.setResourceId("res-1");
        when(allocationRepository.findById("alloc-1")).thenReturn(Optional.of(allocation));

        Resource resource = new Resource();
        resource.setId("res-1");
        resource.setVerifiedDeliveredQuantity(0);
        when(resourceRepository.findById("res-1")).thenReturn(Optional.of(resource));

        Request request = new Request();
        request.setId("req-1");
        Requirement r = new Requirement();
        r.setId("item-1");
        r.setRequiredQuantity(20);
        r.setFulfilledQuantity(0);
        request.setRequirements(new ArrayList<>(List.of(r)));
        when(requestRepository.findById("req-1")).thenReturn(Optional.of(request));

        Fulfilment saved = new Fulfilment();
        saved.setId("f-1");
        saved.setRequestId("req-1");
        saved.setRequirementId("item-1");
        saved.setStatus(Fulfilment.FulfilmentStatus.DELIVERED);
        saved.setDeliveredQuantity(10);
        when(fulfilmentRepository.findByRequestIdAndRequirementId("req-1", "item-1"))
                .thenReturn(List.of(saved));

        Authentication auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("volunteer");

        ConfirmFulfilmentRequest cfr = new ConfirmFulfilmentRequest();
        cfr.setDeliveredQuantity(10);

        service.confirmDelivery(auth, "f-1", cfr);

        assertEquals(10, r.getFulfilledQuantity());
        assertEquals(Request.RequestStatus.PARTIALLY_FULFILLED, request.getStatus());
        assertEquals(10, resource.getVerifiedDeliveredQuantity());
    }

    @Test
    void confirmDeliveryRejectsNegativeQuantity() {
        Fulfilment fulfilment = new Fulfilment();
        fulfilment.setId("f-1");
        fulfilment.setStatus(Fulfilment.FulfilmentStatus.PENDING_DELIVERY);
        when(fulfilmentRepository.findById("f-1")).thenReturn(Optional.of(fulfilment));

        ConfirmFulfilmentRequest cfr = new ConfirmFulfilmentRequest();
        cfr.setDeliveredQuantity(-5);

        Authentication auth = mock(Authentication.class);

        assertThrows(RuntimeException.class, () -> service.confirmDelivery(auth, "f-1", cfr));
    }
}
