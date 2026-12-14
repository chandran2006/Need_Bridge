package com.needbridge.backend.service;

import com.needbridge.backend.model.Resource;
import com.needbridge.backend.realtime.RealtimePublisher;
import com.needbridge.backend.repository.AllocationRepository;
import com.needbridge.backend.repository.ResourceRepository;
import com.needbridge.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResourceServiceTest {

    @Mock ResourceRepository resourceRepository;
    @Mock AllocationRepository allocationRepository;
    @Mock UserRepository userRepository;
    @Mock RealtimePublisher realtimePublisher;

    @InjectMocks ResourceService service;

    private Resource foodResource() {
        Resource resource = new Resource();
        resource.setId("res-1");
        resource.setProviderId("prov-1");
        resource.setCategory("Food");
        resource.setItemName("Rice bags");
        resource.setAvailableQuantity(100);
        resource.setReservedQuantity(0);
        resource.setDispatchedQuantity(0);
        resource.setStatus(Resource.ResourceAvailability.AVAILABLE);
        return resource;
    }

    @Test
    void availabilityChangeIsPublishedAfterTheSave() {
        Resource resource = foodResource();
        when(resourceRepository.findById("res-1")).thenReturn(Optional.of(resource));
        when(resourceRepository.save(any(Resource.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById("prov-1")).thenReturn(Optional.empty());

        service.updateAvailability("res-1", "RESERVED");

        InOrder order = inOrder(resourceRepository, realtimePublisher);
        order.verify(resourceRepository).save(any(Resource.class));
        order.verify(realtimePublisher).toAdmin(eq("RESOURCE_AVAILABILITY_CHANGED"), eq("res-1"),
                eq("RESERVED"), any());
        assertEquals(Resource.ResourceAvailability.RESERVED, resource.getStatus());
    }

    @Test
    void invalidStatusPublishesNothing() {
        when(resourceRepository.findById("res-1")).thenReturn(Optional.of(foodResource()));

        assertThrows(RuntimeException.class, () -> service.updateAvailability("res-1", "NOT_A_STATUS"));

        verifyNoInteractions(realtimePublisher);
    }
}
