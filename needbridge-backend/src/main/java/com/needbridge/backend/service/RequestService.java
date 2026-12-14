package com.needbridge.backend.service;

import com.needbridge.backend.dto.FulfilmentDtos.UnfulfilledResponse;
import com.needbridge.backend.dto.RequestDtos.*;
import com.needbridge.backend.model.Fulfilment;
import com.needbridge.backend.model.Notification;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.FulfilmentRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RequestService {

    private final RequestRepository requestRepository;
    private final UserRepository userRepository;
    private final FulfilmentRepository fulfilmentRepository;
    private final com.needbridge.backend.repository.ResourceRepository resourceRepository;
    private final PriorityAssessmentService priorityAssessmentService;
    private final DuplicateDetectionService duplicateDetectionService;
    private final AIServiceClient aiServiceClient;
    private final com.needbridge.backend.realtime.RealtimePublisher realtimePublisher;
    private final com.needbridge.backend.service.notification.NotificationService notificationService;

    public Request createRequest(Authentication authentication, CreateRequestRequest requestDto) {
        String username = authentication.getName();
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found"));

        Request request = new Request();
        request.setRequesterId(user.getId());
        request.setTitle(requestDto.getTitle());
        request.setDescription(requestDto.getDescription());
        request.setIncidentId(requestDto.getIncidentId());
        request.setLocationDescription(requestDto.getLocationDescription());
        if (requestDto.getLongitude() != null && requestDto.getLatitude() != null) {
            request.setLocation(new org.springframework.data.mongodb.core.geo.GeoJsonPoint(requestDto.getLongitude(), requestDto.getLatitude()));
        }
        request.setCategory(requestDto.getCategory());
        request.setContactPhone(requestDto.getContactPhone());
        request.setSource(requestDto.getSource());
        request.setStatus(Request.RequestStatus.PENDING);
        request.setVerificationStatus("PENDING");
        request.setDuplicateSuspected(false);

        List<Requirement> requirements = requestDto.getRequirements().stream().map(dto -> {
            Requirement r = new Requirement();
            r.setId(java.util.UUID.randomUUID().toString());
            r.setCategory(dto.getCategory());
            r.setItemName(dto.getItemName());
            r.setRequiredQuantity(dto.getRequiredQuantity());
            r.setUnit(dto.getUnit());
            r.setLocation(dto.getLocation());
            r.setNotes(dto.getNotes());
            r.setFulfilledQuantity(0);
            r.setPartialDelivered(0);
            return r;
        }).collect(Collectors.toList());

        request.setRequirements(requirements);

        // AI extraction (optional; the request is still created if the AI service is offline)
        try {
            var aiResult = aiServiceClient.extractFromRequest(requestDto);
            if (aiResult != null) {
                request.setAiConfidence(aiResult.confidence());
                request.setAiExplanation(aiResult.explanation());
            }
        } catch (Exception e) {
            log.warn("AI extraction failed for request creation: {}", e.getMessage());
        }

        // Priority assessment
        var priorityResult = priorityAssessmentService.assess(request);
        request.setPriority(priorityResult.level());
        request.setPriorityScore(priorityResult.score());
        request.setPriorityExplanation(priorityResult.explanation());

        // Duplicate detection (flags only; never deletes or merges)
        var dupResult = duplicateDetectionService.detectDuplicates(request);
        if (dupResult.duplicateSuspected()) {
            request.setDuplicateSuspected(true);
            request.setDuplicateReason(dupResult.reason());
            request.setDuplicateCandidates(dupResult.candidateIds());
        }

        request.setCreatedAt(Instant.now());
        request.setUpdatedAt(Instant.now());

        // Save first. Events are published only after a successful database write.
        Request saved = requestRepository.save(request);
        publishRequestCreated(saved, user);
        return saved;
    }

    /**
     * Announces a new request without leaking private data.
     *
     * - Admin: full operational view
     * - Providers and volunteers: a matching opportunity for the category
     * - The requester: their own request
     * - Public: category, priority and area name only (no exact coordinates,
     *   no contact phone, no description)
     */
    private void publishRequestCreated(Request request, User requester) {
        java.util.Map<String, Object> summary = new java.util.HashMap<>();
        summary.put("requestId", request.getId());
        summary.put("title", request.getTitle());
        summary.put("category", request.getCategory() != null ? request.getCategory() : "");
        summary.put("priority", request.getPriority() != null ? request.getPriority().name() : "MEDIUM");
        summary.put("priorityScore", request.getPriorityScore());
        summary.put("status", request.getStatus() != null ? request.getStatus().name() : "PENDING");
        summary.put("area", request.getLocationDescription() != null ? request.getLocationDescription() : "");
        summary.put("requesterUsername", requester.getUsername());
        summary.put("requirementCount", request.getRequirements() != null ? request.getRequirements().size() : 0);

        realtimePublisher.toAdmin("REQUEST_CREATED", request.getId(), "PENDING", summary);
        realtimePublisher.toRole(Role.RESOURCE_PROVIDER, "REQUEST_CREATED", request.getId(), "PENDING", summary);
        realtimePublisher.toRole(Role.VOLUNTEER, "REQUEST_CREATED", request.getId(), "PENDING", summary);
        realtimePublisher.toUser(requester.getUsername(), "REQUEST_CREATED", request.getId(), "PENDING", summary);

        java.util.Map<String, Object> publicSummary = new java.util.HashMap<>();
        publicSummary.put("requestId", request.getId());
        publicSummary.put("category", request.getCategory() != null ? request.getCategory() : "");
        publicSummary.put("priority", request.getPriority() != null ? request.getPriority().name() : "MEDIUM");
        publicSummary.put("area", request.getLocationDescription() != null ? request.getLocationDescription() : "");
        publicSummary.put("status", "PENDING");
        realtimePublisher.toPublic("REQUEST_CREATED", request.getId(), "PENDING", publicSummary);

        try {
            notificationService.notifyAdmins(Notification.NotificationType.NEW_NOTIFICATION,
                    "New emergency request",
                    String.format("%s (%s, %s)", request.getTitle(),
                            request.getCategory() != null ? request.getCategory() : "uncategorised",
                            request.getPriority() != null ? request.getPriority().name() : "MEDIUM"),
                    request.getId(), "REQUEST");
        } catch (Exception e) {
            log.warn("Admin notification for request {} failed: {}", request.getId(), e.getMessage());
        }
    }

    /** Distance in metres from the nearest matching stock with coordinates. */
    private Integer nearestDistance(Request request,
                                    List<com.needbridge.backend.model.Resource> stock) {
        if (request.getLocation() == null) return null;
        double best = Double.MAX_VALUE;
        for (com.needbridge.backend.model.Resource resource : stock) {
            if (resource.getLocation() == null) continue;
            double distance = haversine(
                    request.getLocation().getX(), request.getLocation().getY(),
                    resource.getLocation().getX(), resource.getLocation().getY());
            if (distance < best) best = distance;
        }
        return best == Double.MAX_VALUE ? null : (int) Math.round(best);
    }

    private double haversine(double lon1, double lat1, double lon2, double lat2) {
        final double radius = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return radius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** Same rule the allocation service uses: a blank unit matches anything. */
    private boolean unitCompatible(String resourceUnit, String requirementUnit) {
        if (resourceUnit == null || resourceUnit.isBlank()) return true;
        if (requirementUnit == null || requirementUnit.isBlank()) return true;
        return resourceUnit.equalsIgnoreCase(requirementUnit);
    }

    public Page<Request> findAll(PageRequest pageRequest) {
        return requestRepository.findAll(pageRequest);
    }

    public Page<Request> findByRequesterId(String requesterId, PageRequest pageRequest) {
        return requestRepository.findByRequesterId(requesterId, pageRequest);
    }

    public Page<Request> findByStatus(Request.RequestStatus status, PageRequest pageRequest) {
        return requestRepository.findByStatus(status, pageRequest);
    }

    public Request findById(String id) {
        return requestRepository.findById(id).orElse(null);
    }

    /**
     * Open requests a provider can serve with the stock it still has.
     *
     * A request is listed only when at least one of its requirements uses a
     * category the provider has available stock in, and that requirement still
     * has an outstanding quantity. The provider never sees the requester's
     * phone number or exact coordinates here.
     */
    public List<AvailableRequestResponse> findAvailableForProvider(String providerId) {
        return findAvailableForProvider(providerId, null);
    }

    /**
     * Same feed, with an optional radius in metres. The distance is measured
     * from the provider's nearest matching stock that has coordinates to the
     * request location. A request without coordinates is left out when a radius
     * filter is used, because its distance is unknown.
     */
    public List<AvailableRequestResponse> findAvailableForProvider(String providerId, Double maxDistanceMeters) {
        if (providerId == null) return List.of();

        User provider = userRepository.findById(providerId).orElse(null);
        if (provider != null && provider.getProviderProfile() != null
                && !provider.getProviderProfile().isAcceptingAllocations()) {
            // The provider paused new opportunities in its availability settings.
            return List.of();
        }

        List<com.needbridge.backend.model.Resource> stock = resourceRepository
                .findByProviderId(providerId, PageRequest.of(0, 500))
                .getContent()
                .stream()
                .filter(resource -> resource.getCategory() != null && resource.getAvailableQuantity() > 0)
                .toList();
        if (stock.isEmpty()) return List.of();

        List<AvailableRequestResponse> feed = new ArrayList<>();
        for (Request request : requestRepository.findOpenRequests()) {
            if (request.getRequirements() == null) continue;
            List<AvailableRequirement> matches = new ArrayList<>();
            for (Requirement requirement : request.getRequirements()) {
                if (requirement.getCategory() == null) continue;

                // Only stock in the same category and a compatible unit can
                // serve this requirement, so the offer never fails on units.
                int myStock = stock.stream()
                        .filter(resource -> requirement.getCategory()
                                .equalsIgnoreCase(resource.getCategory()))
                        .filter(resource -> unitCompatible(resource.getUnit(), requirement.getUnit()))
                        .mapToInt(com.needbridge.backend.model.Resource::getAvailableQuantity)
                        .sum();
                if (myStock <= 0) continue;

                int delivered = getDeliveredQuantity(request.getId(), requirement.getId());
                int remaining = Math.max(0, requirement.getRequiredQuantity() - delivered);
                if (remaining <= 0) continue;

                matches.add(AvailableRequirement.builder()
                        .requirementId(requirement.getId())
                        .category(requirement.getCategory())
                        .itemName(requirement.getItemName())
                        .requiredQuantity(requirement.getRequiredQuantity())
                        .fulfilledQuantity(delivered)
                        .remainingQuantity(remaining)
                        .unit(requirement.getUnit())
                        .yourAvailableQuantity(myStock)
                        .build());
            }
            if (matches.isEmpty()) continue;

            Integer distance = nearestDistance(request, stock);
            if (maxDistanceMeters != null && maxDistanceMeters > 0) {
                if (distance == null || distance > maxDistanceMeters) continue;
            }

            feed.add(AvailableRequestResponse.builder()
                    .id(request.getId())
                    .title(request.getTitle())
                    .category(request.getCategory())
                    .locationDescription(request.getLocationDescription())
                    .priority(request.getPriority())
                    .priorityScore(request.getPriorityScore())
                    .status(request.getStatus())
                    .verificationStatus(request.getVerificationStatus())
                    .createdAt(request.getCreatedAt())
                    .distanceMeters(distance)
                    .requirements(matches)
                    .build());
        }

        feed.sort(java.util.Comparator
                .comparing(AvailableRequestResponse::getPriorityScore).reversed()
                .thenComparing(AvailableRequestResponse::getCreatedAt,
                        java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
        return feed;
    }

    public List<Request> findUrgentRequests() {
        return requestRepository.findUrgentRequests(Request.Priority.CRITICAL, Request.Priority.HIGH);
    }

    public List<UnfulfilledResponse> findUnfulfilledRequests() {
        List<Request> openRequests = requestRepository.findOpenRequests();
        List<UnfulfilledResponse> result = new ArrayList<>();
        for (Request request : openRequests) {
            if (request.getRequirements() == null) continue;
            for (Requirement req : request.getRequirements()) {
                int delivered = getDeliveredQuantity(request.getId(), req.getId());
                int unfulfilled = Math.max(0, req.getRequiredQuantity() - delivered);
                if (unfulfilled > 0) {
                    result.add(UnfulfilledResponse.builder()
                            .requestId(request.getId())
                            .requirementId(req.getId())
                            .requiredQuantity(req.getRequiredQuantity())
                            .fulfilledQuantity(delivered)
                            .unfulfilledQuantity(unfulfilled)
                            .category(req.getCategory())
                            .itemName(req.getItemName())
                            .status(request.getStatus() != null ? request.getStatus().name() : null)
                            .lastActivity(request.getUpdatedAt() != null ? request.getUpdatedAt().toString() : null)
                            .build());
                }
            }
        }
        return result;
    }

    public Request updateRequest(String id, UpdateRequestRequest update) {
        Request request = requestRepository.findById(id).orElseThrow(() -> new RuntimeException("Request not found"));
        if (update.getTitle() != null) request.setTitle(update.getTitle());
        if (update.getDescription() != null) request.setDescription(update.getDescription());
        if (update.getLocationDescription() != null) request.setLocationDescription(update.getLocationDescription());
        if (update.getLongitude() != null && update.getLatitude() != null) {
            request.setLocation(new org.springframework.data.mongodb.core.geo.GeoJsonPoint(update.getLongitude(), update.getLatitude()));
        }
        if (update.getRequirements() != null) {
            List<Requirement> existing = request.getRequirements() != null ? request.getRequirements() : new ArrayList<>();
            List<Requirement> updatedRequirements = new ArrayList<>();
            for (RequirementDto dto : update.getRequirements()) {
                if (dto.getId() != null && !dto.getId().isBlank()) {
                    Requirement target = existing.stream()
                            .filter(r -> dto.getId().equals(r.getId()))
                            .findFirst()
                            .orElseThrow(() -> new RuntimeException("Requirement not found: " + dto.getId()));
                    target.setCategory(dto.getCategory());
                    target.setItemName(dto.getItemName());
                    target.setRequiredQuantity(dto.getRequiredQuantity());
                    target.setUnit(dto.getUnit());
                    target.setLocation(dto.getLocation());
                    target.setNotes(dto.getNotes());
                    updatedRequirements.add(target);
                } else {
                    Requirement r = new Requirement();
                    r.setId(java.util.UUID.randomUUID().toString());
                    r.setCategory(dto.getCategory());
                    r.setItemName(dto.getItemName());
                    r.setRequiredQuantity(dto.getRequiredQuantity());
                    r.setUnit(dto.getUnit());
                    r.setLocation(dto.getLocation());
                    r.setNotes(dto.getNotes());
                    r.setFulfilledQuantity(0);
                    r.setPartialDelivered(0);
                    updatedRequirements.add(r);
                }
            }
            request.setRequirements(updatedRequirements);
        }
        request.setUpdatedAt(Instant.now());
        // Save first. Providers, volunteers and the requester hear about it after.
        Request saved = requestRepository.save(request);
        publishRequestUpdated(saved);
        return saved;
    }

    /**
     * Announces an edited request after the save. Same safe summary as the
     * create event: no phone number, no exact coordinates, no description body.
     */
    private void publishRequestUpdated(Request request) {
        String status = request.getStatus() != null ? request.getStatus().name() : "PENDING";
        java.util.Map<String, Object> summary = safeSummary(request, status);

        realtimePublisher.toAdmin("REQUEST_UPDATED", request.getId(), status, summary);
        realtimePublisher.toRole(Role.RESOURCE_PROVIDER, "REQUEST_UPDATED", request.getId(), status, summary);
        realtimePublisher.toRole(Role.VOLUNTEER, "REQUEST_UPDATED", request.getId(), status, summary);
        String owner = userRepository.findById(request.getRequesterId())
                .map(User::getUsername)
                .orElse(null);
        realtimePublisher.toUser(owner, "REQUEST_UPDATED", request.getId(), status, summary);

        java.util.Map<String, Object> publicSummary = new java.util.HashMap<>();
        publicSummary.put("requestId", request.getId());
        publicSummary.put("category", request.getCategory() != null ? request.getCategory() : "");
        publicSummary.put("priority", request.getPriority() != null ? request.getPriority().name() : "MEDIUM");
        publicSummary.put("area", request.getLocationDescription() != null ? request.getLocationDescription() : "");
        publicSummary.put("status", status);
        realtimePublisher.toPublic("REQUEST_UPDATED", request.getId(), status, publicSummary);
    }

    /** Display-safe fields shared by the request events. */
    private java.util.Map<String, Object> safeSummary(Request request, String status) {
        java.util.Map<String, Object> summary = new java.util.HashMap<>();
        summary.put("requestId", request.getId());
        summary.put("title", request.getTitle());
        summary.put("category", request.getCategory() != null ? request.getCategory() : "");
        summary.put("priority", request.getPriority() != null ? request.getPriority().name() : "MEDIUM");
        summary.put("status", status);
        summary.put("area", request.getLocationDescription() != null ? request.getLocationDescription() : "");
        summary.put("requirementCount", request.getRequirements() != null ? request.getRequirements().size() : 0);
        return summary;
    }

    public Request updateStatus(String id, String status) {
        Request request = requestRepository.findById(id).orElseThrow(() -> new RuntimeException("Request not found"));
        Request.RequestStatus previousStatus = request.getStatus();
        try {
            request.setStatus(Request.RequestStatus.valueOf(status));
        } catch (Exception e) {
            throw new RuntimeException("Invalid status: " + status);
        }
        request.setUpdatedAt(Instant.now());
        // Save first. Events are published only after a successful database write.
        Request saved = requestRepository.save(request);
        if (saved.getStatus() == Request.RequestStatus.CANCELLED
                && previousStatus != Request.RequestStatus.CANCELLED) {
            publishRequestCancelled(saved);
        } else if (saved.getStatus() != previousStatus) {
            publishRequestUpdated(saved);
        }
        return saved;
    }

    /**
     * Announces a cancelled request after the save.
     *
     * The payload holds display-safe fields only: no contact phone, no exact
     * coordinates, no description text. Admin, providers, volunteers, the
     * requester and the public topic all get the same safe summary.
     */
    private void publishRequestCancelled(Request request) {
        String cancelledStatus = Request.RequestStatus.CANCELLED.name();
        java.util.Map<String, Object> summary = new java.util.HashMap<>();
        summary.put("requestId", request.getId());
        summary.put("title", request.getTitle());
        summary.put("category", request.getCategory() != null ? request.getCategory() : "");
        summary.put("priority", request.getPriority() != null ? request.getPriority().name() : "MEDIUM");
        summary.put("status", cancelledStatus);
        summary.put("area", request.getLocationDescription() != null ? request.getLocationDescription() : "");

        realtimePublisher.toAdmin("REQUEST_CANCELLED", request.getId(), cancelledStatus, summary);
        realtimePublisher.toRole(Role.RESOURCE_PROVIDER, "REQUEST_CANCELLED", request.getId(), cancelledStatus, summary);
        realtimePublisher.toRole(Role.VOLUNTEER, "REQUEST_CANCELLED", request.getId(), cancelledStatus, summary);
        realtimePublisher.toPublic("REQUEST_CANCELLED", request.getId(), cancelledStatus, summary);

        String requesterUsername = userRepository.findById(request.getRequesterId())
                .map(User::getUsername)
                .orElse(null);
        realtimePublisher.toUser(requesterUsername, "REQUEST_CANCELLED", request.getId(), cancelledStatus, summary);

        try {
            notificationService.notifyAdmins(Notification.NotificationType.NEW_NOTIFICATION,
                    "Request cancelled",
                    String.format("%s (%s, %s)", request.getTitle(),
                            request.getCategory() != null ? request.getCategory() : "uncategorised",
                            request.getLocationDescription() != null ? request.getLocationDescription() : "no area"),
                    request.getId(), "REQUEST");
        } catch (Exception e) {
            log.warn("Admin notification for cancelled request {} failed: {}", request.getId(), e.getMessage());
        }
    }

    private int getDeliveredQuantity(String requestId, String requirementId) {
        if (requirementId == null) return 0;
        return fulfilmentRepository.findByRequestIdAndRequirementId(requestId, requirementId)
                .stream()
                .filter(f -> f.getStatus() == Fulfilment.FulfilmentStatus.DELIVERED
                        || f.getStatus() == Fulfilment.FulfilmentStatus.CONFIRMED)
                .mapToInt(Fulfilment::getDeliveredQuantity)
                .sum();
    }
}
