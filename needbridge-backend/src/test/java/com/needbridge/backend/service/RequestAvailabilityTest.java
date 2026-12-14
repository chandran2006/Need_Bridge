package com.needbridge.backend.service;

import com.needbridge.backend.dto.RequestDtos.AvailableRequestResponse;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.model.Resource;
import com.needbridge.backend.realtime.RealtimePublisher;
import com.needbridge.backend.repository.FulfilmentRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.ResourceRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.service.notification.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * The provider opportunity feed. A provider sees an open request only when its
 * own stock covers a requirement category and that requirement is still short.
 */
@ExtendWith(MockitoExtension.class)
class RequestAvailabilityTest {

    @Mock RequestRepository requestRepository;
    @Mock ResourceRepository resourceRepository;
    @Mock FulfilmentRepository fulfilmentRepository;
    @Mock UserRepository userRepository;
    @Mock PriorityAssessmentService priorityAssessmentService;
    @Mock DuplicateDetectionService duplicateDetectionService;
    @Mock AIServiceClient aiServiceClient;
    @Mock RealtimePublisher realtimePublisher;
    @Mock NotificationService notificationService;

    @InjectMocks RequestService requestService;

    private Resource stock(String id, String providerId, String category, int available) {
        return stock(id, providerId, category, available, null);
    }

    private Resource stock(String id, String providerId, String category, int available, String unit) {
        return Resource.builder()
                .id(id)
                .providerId(providerId)
                .category(category)
                .unit(unit)
                .availableQuantity(available)
                .status(Resource.ResourceAvailability.AVAILABLE)
                .build();
    }

    private Requirement requirement(String category, int required) {
        return requirement(category, required, "kits");
    }

    private Requirement requirement(String category, int required, String unit) {
        return Requirement.builder()
                .id(UUID.randomUUID().toString())
                .category(category)
                .itemName(category + " kits")
                .requiredQuantity(required)
                .fulfilledQuantity(0)
                .unit(unit)
                .build();
    }

    private Request request(String id, String title, Requirement... requirements) {
        return Request.builder()
                .id(id)
                .requesterId("q-1")
                .title(title)
                .category(requirements[0].getCategory())
                .priority(Request.Priority.HIGH)
                .priorityScore(70)
                .status(Request.RequestStatus.ACTIVE)
                .verificationStatus("VERIFIED")
                .createdAt(Instant.now())
                .requirements(List.of(requirements))
                .build();
    }

    private Page<Resource> pageOf(List<Resource> resources) {
        return new PageImpl<>(resources);
    }

    @Test
    void feedListsOnlyRequestsCoveredByTheProviderStock() {
        when(resourceRepository.findByProviderId(eq("p-1"), any(Pageable.class)))
                .thenReturn(pageOf(List.of(stock("r-1", "p-1", "Food", 40))));
        when(requestRepository.findOpenRequests()).thenReturn(List.of(
                request("req-food", "Food for 30 families", requirement("Food", 50)),
                request("req-medicine", "Medicine for the clinic", requirement("Medicine", 20))));

        List<AvailableRequestResponse> feed = requestService.findAvailableForProvider("p-1");

        assertEquals(1, feed.size());
        assertEquals("req-food", feed.get(0).getId());
        assertEquals(1, feed.get(0).getRequirements().size());
        assertEquals(50, feed.get(0).getRequirements().get(0).getRemainingQuantity());
        assertEquals(40, feed.get(0).getRequirements().get(0).getYourAvailableQuantity());
    }

    @Test
    void feedSkipsRequirementsThatAreAlreadyCovered() {
        Requirement covered = requirement("Food", 10);
        when(resourceRepository.findByProviderId(eq("p-1"), any(Pageable.class)))
                .thenReturn(pageOf(List.of(stock("r-1", "p-1", "Food", 40))));
        when(requestRepository.findOpenRequests())
                .thenReturn(List.of(request("req-food", "Food for 10 families", covered)));
        when(fulfilmentRepository.findByRequestIdAndRequirementId("req-food", covered.getId()))
                .thenReturn(List.of(com.needbridge.backend.model.Fulfilment.builder()
                        .id("f-1")
                        .deliveredQuantity(10)
                        .status(com.needbridge.backend.model.Fulfilment.FulfilmentStatus.DELIVERED)
                        .build()));

        assertTrue(requestService.findAvailableForProvider("p-1").isEmpty());
    }

    @Test
    void feedSkipsStockWithAnIncompatibleUnit() {
        when(resourceRepository.findByProviderId(eq("p-1"), any(Pageable.class)))
                .thenReturn(pageOf(List.of(stock("r-1", "p-1", "Food", 40, "bags"))));
        when(requestRepository.findOpenRequests())
                .thenReturn(List.of(request("req-food", "Food for 30 families", requirement("Food", 50, "packets"))));

        assertTrue(requestService.findAvailableForProvider("p-1").isEmpty());
    }

    @Test
    void feedIsEmptyWithoutAvailableStock() {
        when(resourceRepository.findByProviderId(eq("p-1"), any(Pageable.class)))
                .thenReturn(pageOf(List.of(stock("r-1", "p-1", "Food", 0))));

        assertTrue(requestService.findAvailableForProvider("p-1").isEmpty());
    }

    @Test
    void feedRequiresAProviderId() {
        assertTrue(requestService.findAvailableForProvider(null).isEmpty());
    }

    @Test
    void feedSortsByPriorityScoreFirst() {
        Requirement low = requirement("Food", 50);
        Requirement high = requirement("Food", 10);
        Request lowPriority = request("req-low", "Small need", low);
        lowPriority.setPriority(Request.Priority.LOW);
        lowPriority.setPriorityScore(20);
        Request highPriority = request("req-high", "Urgent need", high);
        highPriority.setPriority(Request.Priority.CRITICAL);
        highPriority.setPriorityScore(95);

        when(resourceRepository.findByProviderId(eq("p-1"), any(Pageable.class)))
                .thenReturn(pageOf(List.of(stock("r-1", "p-1", "Food", 100))));
        when(requestRepository.findOpenRequests()).thenReturn(List.of(lowPriority, highPriority));
        when(fulfilmentRepository.findByRequestIdAndRequirementId(any(), any())).thenReturn(List.of());

        List<AvailableRequestResponse> feed = requestService.findAvailableForProvider("p-1");

        assertEquals(2, feed.size());
        assertEquals("req-high", feed.get(0).getId());
    }

    @Test
    void feedUsesTheFirstPageOfProviderStock() {
        when(resourceRepository.findByProviderId("p-1", PageRequest.of(0, 500)))
                .thenReturn(pageOf(List.of()));

        assertTrue(requestService.findAvailableForProvider("p-1").isEmpty());
    }
}
