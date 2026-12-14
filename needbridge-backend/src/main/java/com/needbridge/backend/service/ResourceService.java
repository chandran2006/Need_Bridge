package com.needbridge.backend.service;

import com.needbridge.backend.dto.ResourceDtos.*;
import com.needbridge.backend.model.Allocation;
import com.needbridge.backend.model.Resource;
import com.needbridge.backend.repository.AllocationRepository;
import com.needbridge.backend.repository.ResourceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ResourceService {

    private final ResourceRepository resourceRepository;
    private final AllocationRepository allocationRepository;
    private final com.needbridge.backend.repository.UserRepository userRepository;
    private final com.needbridge.backend.realtime.RealtimePublisher realtimePublisher;

    public ResourceResponse createResource(String providerId, CreateResourceRequest request) {
        Resource resource = new Resource();
        resource.setProviderId(providerId);
        resource.setCategory(request.getCategory());
        resource.setItemName(request.getItemName());
        resource.setTotalQuantity(request.getTotalQuantity());
        resource.setAvailableQuantity(request.getTotalQuantity());
        resource.setReservedQuantity(0);
        resource.setDispatchedQuantity(0);
        resource.setVerifiedDeliveredQuantity(0);
        resource.setUnit(request.getUnit());
        resource.setExpiryDate(request.getExpiryDate());
        resource.setLocationDescription(request.getLocationDescription());
        if (request.getLongitude() != null && request.getLatitude() != null) {
            resource.setLocation(new org.springframework.data.mongodb.core.geo.GeoJsonPoint(request.getLongitude(), request.getLatitude()));
        }
        resource.setStatus(Resource.ResourceAvailability.AVAILABLE);
        resource.setVerified(false);
        resource.setVerificationStatus("PENDING");
        resource.setCreatedAt(Instant.now());
        resource.setUpdatedAt(Instant.now());

        Resource saved = resourceRepository.save(resource);
        publishResource("RESOURCE_UPDATED", saved, saved.getProviderId());
        return toResponse(saved);
    }

    /** Sends the resource change to admins and to the provider who owns it. */
    private void publishResource(String eventType, Resource resource, String providerId) {
        Map<String, Object> payload = Map.of(
                "resourceId", resource.getId(),
                "category", resource.getCategory() != null ? resource.getCategory() : "",
                "itemName", resource.getItemName() != null ? resource.getItemName() : "",
                "availableQuantity", resource.getAvailableQuantity(),
                "reservedQuantity", resource.getReservedQuantity(),
                "dispatchedQuantity", resource.getDispatchedQuantity(),
                "status", resource.getStatus() != null ? resource.getStatus().name() : "AVAILABLE",
                "verified", resource.isVerified());
        String status = resource.getStatus() != null ? resource.getStatus().name() : "AVAILABLE";
        realtimePublisher.toAdmin(eventType, resource.getId(), status, payload);
        resourceProviderUsername(providerId)
                .ifPresent(username -> realtimePublisher.toUser(username, eventType, resource.getId(), status, payload));
    }

    private java.util.Optional<String> resourceProviderUsername(String providerId) {
        if (providerId == null) return java.util.Optional.empty();
        return userRepository.findById(providerId)
                .map(com.needbridge.backend.model.User::getUsername);
    }

    public Page<ResourceResponse> getByProviderId(String providerId, int page, int size) {
        Page<Resource> resources = resourceRepository.findByProviderId(providerId, PageRequest.of(page, size));
        return resources.map(this::toResponse);
    }

    public Page<ResourceResponse> getAllResources(int page, int size, String category, String status) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        if (category != null && status != null) {
            return resourceRepository.findByCategoryAndStatus(category, Resource.ResourceAvailability.valueOf(status), pageRequest)
                    .map(this::toResponse);
        } else if (category != null) {
            return resourceRepository.findByCategory(category, pageRequest).map(this::toResponse);
        } else if (status != null) {
            return resourceRepository.findByStatus(Resource.ResourceAvailability.valueOf(status), pageRequest)
                    .map(this::toResponse);
        }
        return resourceRepository.findAll(pageRequest).map(this::toResponse);
    }

    public ResourceResponse findById(String id) {
        return resourceRepository.findById(id)
                .map(this::toResponse)
                .orElse(null);
    }

    @Transactional
    public ResourceResponse updateResource(String id, UpdateResourceRequest request) {
        Resource resource = resourceRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Resource not found"));

        if (request.getItemName() != null) resource.setItemName(request.getItemName());
        if (request.getTotalQuantity() > 0) {
            int delta = request.getTotalQuantity() - resource.getTotalQuantity();
            resource.setTotalQuantity(request.getTotalQuantity());
            resource.setAvailableQuantity(resource.getAvailableQuantity() + delta);
        }
        if (request.getExpiryDate() != null) resource.setExpiryDate(request.getExpiryDate());
        if (request.getLocationDescription() != null) resource.setLocationDescription(request.getLocationDescription());
        if (request.getLongitude() != null && request.getLatitude() != null) {
            resource.setLocation(new org.springframework.data.mongodb.core.geo.GeoJsonPoint(request.getLongitude(), request.getLatitude()));
        }
        resource.setUpdatedAt(Instant.now());

        Resource saved = resourceRepository.save(resource);
        publishResource("RESOURCE_UPDATED", saved, saved.getProviderId());
        return toResponse(saved);
    }

    @Transactional
    public ResourceResponse updateAvailability(String id, String status) {
        Resource resource = resourceRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Resource not found"));

        try {
            resource.setStatus(Resource.ResourceAvailability.valueOf(status));
        } catch (Exception e) {
            throw new RuntimeException("Invalid status: " + status);
        }
        resource.setUpdatedAt(Instant.now());

        // Save first, then publish. A socket failure must not undo the change.
        Resource saved = resourceRepository.save(resource);
        publishResource("RESOURCE_AVAILABILITY_CHANGED", saved, saved.getProviderId());
        return toResponse(saved);
    }

    public List<NearbyResourceResponse> findNearbyResources(double longitude, double latitude, double maxDistanceMeters) {
        List<Resource> resources = resourceRepository.findNearbyResources(longitude, latitude, maxDistanceMeters);
        return resources.stream()
                .map(resource -> {
                    double distance = 0;
                    if (resource.getLocation() != null) {
                        distance = calculateDistance(
                                longitude, latitude,
                                resource.getLocation().getX(), resource.getLocation().getY()
                        );
                    }
                    return NearbyResourceResponse.builder()
                            .resource(toResponse(resource))
                            .distanceMeters(distance)
                            .build();
                })
                .collect(Collectors.toList());
    }

    public List<NearbyResourceResponse> findNearbyProviders(double longitude, double latitude, double maxDistanceMeters) {
        List<Resource> resources = resourceRepository.findNearbyResources(longitude, latitude, maxDistanceMeters);
        return resources.stream()
                .filter(r -> r.getStatus() == Resource.ResourceAvailability.AVAILABLE && r.isVerified())
                .map(resource -> {
                    double distance = 0;
                    if (resource.getLocation() != null) {
                        distance = calculateDistance(
                                longitude, latitude,
                                resource.getLocation().getX(), resource.getLocation().getY()
                        );
                    }
                    return NearbyResourceResponse.builder()
                            .resource(toResponse(resource))
                            .distanceMeters(distance)
                            .build();
                })
                .collect(Collectors.toList());
    }

    public Page<ResourceResponse> getAvailableResources(int page, int size, String category) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        if (category != null && !category.isBlank()) {
            return resourceRepository.findAvailableByCategory(category, pageRequest).map(this::toResponse);
        }
        return resourceRepository.findVerifiedAvailableResources(Instant.now(), pageRequest).map(this::toResponse);
    }

    private double calculateDistance(double lon1, double lat1, double lon2, double lat2) {
        final double R = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                        Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    private ResourceResponse toResponse(Resource resource) {
        return ResourceResponse.builder()
                .id(resource.getId())
                .providerId(resource.getProviderId())
                .category(resource.getCategory())
                .itemName(resource.getItemName())
                .totalQuantity(resource.getTotalQuantity())
                .availableQuantity(resource.getAvailableQuantity())
                .reservedQuantity(resource.getReservedQuantity())
                .dispatchedQuantity(resource.getDispatchedQuantity())
                .verifiedDeliveredQuantity(resource.getVerifiedDeliveredQuantity())
                .unit(resource.getUnit())
                .expiryDate(resource.getExpiryDate())
                .locationDescription(resource.getLocationDescription())
                .longitude(resource.getLocation() != null ? resource.getLocation().getX() : null)
                .latitude(resource.getLocation() != null ? resource.getLocation().getY() : null)
                .status(resource.getStatus().name())
                .verified(resource.isVerified())
                .verificationStatus(resource.getVerificationStatus())
                .createdAt(resource.getCreatedAt())
                .build();
    }
}
