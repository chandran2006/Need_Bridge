package com.needbridge.backend.service;

import com.needbridge.backend.dto.MatchingDtos.*;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ResourceMatchingService {

    private final ResourceRepository resourceRepository;
    private final AllocationRepository allocationRepository;
    private final FulfilmentRepository fulfilmentRepository;
    private final RequestRepository requestRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final com.needbridge.backend.realtime.RealtimePublisher realtimePublisher;
    private final com.needbridge.backend.service.notification.NotificationService notificationService;
    private final MongoTemplate mongoTemplate;

    /**
     * Resolves the requirement ID that belongs to the request. If the caller does not
     * supply one, the first requirement of the request is used. A requirement ID that
     * does not belong to the request is rejected.
     */
    public String resolveRequirementId(String requestId, String requirementId) {
        Request request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));
        if (request.getRequirements() == null || request.getRequirements().isEmpty()) {
            throw new RuntimeException("Request has no requirements");
        }
        if (requirementId == null || requirementId.isBlank()) {
            Requirement first = request.getRequirements().get(0);
            if (first.getId() == null || first.getId().isBlank()) {
                throw new RuntimeException("Requirement has no id");
            }
            return first.getId();
        }
        boolean belongs = request.getRequirements().stream()
                .anyMatch(r -> requirementId.equals(r.getId()));
        if (!belongs) {
            throw new RuntimeException("Requirement not found for this request");
        }
        return requirementId;
    }

    public MatchResult matchResources(String requestId, String requirementId) {
        Request request = requestRepository.findById(requestId).orElse(null);
        if (request == null) {
            return MatchResult.builder().requirementId(requirementId).candidates(List.of())
                    .explanation("Request not found").build();
        }
        if (request.getRequirements() == null) {
            return MatchResult.builder().requirementId(requirementId).candidates(List.of())
                    .explanation("Request has no requirements").build();
        }

        Optional<Requirement> requirementOpt = request.getRequirements().stream()
                .filter(r -> r.getId() != null && r.getId().equals(requirementId))
                .findFirst();

        if (requirementOpt.isEmpty()) {
            return MatchResult.builder().requirementId(requirementId).candidates(List.of())
                    .explanation("Requirement not found").build();
        }

        Requirement requirement = requirementOpt.get();
        List<MatchCandidate> candidates = new ArrayList<>();

        Page<Resource> availableResources = resourceRepository.findAvailableByCategory(
                requirement.getCategory(),
                PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "availableQuantity"))
        );

        for (Resource resource : availableResources.getContent()) {
            if (resource.getAvailableQuantity() <= 0) continue;
            if (!unitCompatible(resource.getUnit(), requirement.getUnit())) continue;

            boolean fullyCovers = resource.getAvailableQuantity() >= requirement.getRequiredQuantity();
            double score = calculateMatchScore(resource, requirement, request);
            String reason = String.format("%s %s available%s, verified: %b, expires: %s",
                    resource.getAvailableQuantity(),
                    resource.getUnit() != null ? resource.getUnit() : "",
                    fullyCovers ? " (covers full requirement)" : " (partial; combine providers)",
                    resource.isVerified(),
                    resource.getExpiryDate() != null ? resource.getExpiryDate() : "none");

            candidates.add(MatchCandidate.builder()
                    .resourceId(resource.getId())
                    .providerId(resource.getProviderId())
                    .category(resource.getCategory())
                    .itemName(resource.getItemName())
                    .availableQuantity(resource.getAvailableQuantity())
                    .distanceMeters(distanceMeters(request, resource))
                    .matchScore(score)
                    .matchReason(reason)
                    .expiryDate(resource.getExpiryDate())
                    .verified(resource.isVerified())
                    .build());
        }

        candidates.sort((a, b) -> Double.compare(b.getMatchScore(), a.getMatchScore()));

        String explanation = String.format("Found %d candidate resources for %s (%s). " +
                        "Matching uses category, unit, availability, verification, expiry and location. " +
                        "Partial candidates can be combined across providers.",
                candidates.size(), requirement.getItemName(), requirement.getCategory());

        return MatchResult.builder().requirementId(requirementId).candidates(candidates)
                .explanation(explanation).build();
    }

    private boolean unitCompatible(String resourceUnit, String requirementUnit) {
        if (resourceUnit == null || resourceUnit.isBlank()) return true;
        if (requirementUnit == null || requirementUnit.isBlank()) return true;
        return resourceUnit.equalsIgnoreCase(requirementUnit);
    }

    private int distanceMeters(Request request, Resource resource) {
        if (request.getLocation() == null || resource.getLocation() == null) return 0;
        return (int) Math.round(calculateDistance(
                request.getLocation().getX(), request.getLocation().getY(),
                resource.getLocation().getX(), resource.getLocation().getY()));
    }

    private double calculateMatchScore(Resource resource, Requirement requirement, Request request) {
        double score = 0;

        // Category match
        score += 0.3;

        // Availability match
        double availableRatio = (double) resource.getAvailableQuantity() / Math.max(1, requirement.getRequiredQuantity());
        score += Math.min(0.4, availableRatio * 0.2);

        // Verification
        if (resource.isVerified()) {
            score += 0.2;
        }

        // Expiry - prefer resources with longer validity
        if (resource.getExpiryDate() != null) {
            long daysUntilExpiry = java.time.Duration.between(Instant.now(), resource.getExpiryDate()).toDays();
            if (daysUntilExpiry > 30) {
                score += 0.1;
            } else if (daysUntilExpiry > 7) {
                score += 0.05;
            }
        }

        // Location proximity (if request has location)
        if (request.getLocation() != null && resource.getLocation() != null) {
            double distance = calculateDistance(
                    request.getLocation().getX(), request.getLocation().getY(),
                    resource.getLocation().getX(), resource.getLocation().getY()
            );
            if (distance < 10000) {
                score += Math.max(0, 0.1 - distance / 100000);
            }
        }

        return Math.min(1.0, score);
    }

    private double calculateDistance(double lon1, double lat1, double lon2, double lat2) {
        final double R = 6371000; // Earth radius in meters
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                        Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    @Transactional
    public AllocationResponse createAllocation(AllocationRequest request) {
        if (request.getQuantity() <= 0) {
            throw new RuntimeException("Quantity must be positive");
        }
        Request req = requestRepository.findById(request.getRequestId())
                .orElseThrow(() -> new RuntimeException("Request not found"));
        if (req.getRequirements() == null) {
            throw new RuntimeException("Request has no requirements");
        }
        Requirement requirement = req.getRequirements().stream()
                .filter(r -> r.getId() != null && r.getId().equals(request.getRequirementId()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Requirement not found for this request"));

        Resource resource = resourceRepository.findById(request.getResourceId())
                .orElseThrow(() -> new RuntimeException("Resource not found"));

        if (resource.getCategory() == null || requirement.getCategory() == null
                || !resource.getCategory().equalsIgnoreCase(requirement.getCategory())) {
            throw new RuntimeException("Resource category does not match requirement");
        }
        if (!unitCompatible(resource.getUnit(), requirement.getUnit())) {
            throw new RuntimeException("Resource unit does not match requirement");
        }

        // Atomic reservation: only succeeds if enough quantity is still available.
        Resource reserved = reserveAtomically(request.getResourceId(), request.getQuantity());
        if (reserved == null) {
            throw new RuntimeException("Insufficient resource quantity available");
        }

        Allocation allocation = new Allocation();
        allocation.setRequestId(request.getRequestId());
        allocation.setRequirementId(request.getRequirementId());
        allocation.setResourceId(request.getResourceId());
        allocation.setProviderId(reserved.getProviderId());
        allocation.setVolunteerId(request.getVolunteerId());
        allocation.setQuantity(request.getQuantity());
        allocation.setUnit(reserved.getUnit());
        allocation.setStatus(Allocation.AllocationStatus.PENDING);
        addHistory(allocation, Allocation.AllocationStatus.PENDING.name(), "provider");
        if (request.getDeliveryInstructions() != null) allocation.setDeliveryInstructions(request.getDeliveryInstructions());
        if (request.getPickupAddress() != null) allocation.setPickupAddress(request.getPickupAddress());
        if (request.getDeliveryAddress() != null) allocation.setDeliveryAddress(request.getDeliveryAddress());
        allocation.setCreatedAt(Instant.now());
        allocation.setUpdatedAt(Instant.now());

        allocation = allocationRepository.save(allocation);

        publishAllocation("ALLOCATION_CREATED", allocation,
                Map.of("requestTitle", req.getTitle() != null ? req.getTitle() : ""));

        return toResponse(allocation);
    }

    private Resource reserveAtomically(String resourceId, int quantity) {
        Query query = Query.query(Criteria.where("_id").is(resourceId)
                .and("availableQuantity").gte(quantity));
        Update update = new Update()
                .inc("availableQuantity", -quantity)
                .inc("reservedQuantity", quantity);
        Resource updated = mongoTemplate.findAndModify(
                query, update, FindAndModifyOptions.options().returnNew(true), Resource.class);
        if (updated != null && updated.getAvailableQuantity() == 0
                && updated.getStatus() == Resource.ResourceAvailability.AVAILABLE) {
            updated.setStatus(Resource.ResourceAvailability.RESERVED);
            resourceRepository.save(updated);
        }
        return updated;
    }

    private Resource adjustResource(String resourceId, int availableDelta, int reservedDelta, int dispatchedDelta) {
        Update update = new Update();
        if (availableDelta != 0) update.inc("availableQuantity", availableDelta);
        if (reservedDelta != 0) update.inc("reservedQuantity", reservedDelta);
        if (dispatchedDelta != 0) update.inc("dispatchedQuantity", dispatchedDelta);
        return mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(resourceId)),
                update, FindAndModifyOptions.options().returnNew(true), Resource.class);
    }

    /**
     * The allocations the signed-in user may see, chosen by role:
     * an admin sees all, a provider sees its own stock, a volunteer sees its
     * assignments plus the open PENDING deliveries. Anyone else sees none.
     */
    public Page<AllocationResponse> getAllocationsForUser(User user, int page, int size) {
        org.springframework.data.domain.Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        List<com.needbridge.backend.model.Role> roles = user.getRoles() != null
                ? user.getRoles() : List.of();

        if (roles.contains(com.needbridge.backend.model.Role.ADMIN)) {
            return allocationRepository.findAll(pageable).map(this::toResponse);
        }
        if (roles.contains(com.needbridge.backend.model.Role.RESOURCE_PROVIDER)
                && user.getProviderProfile() != null && user.getProviderProfile().isActive()) {
            return allocationRepository.findByProviderId(user.getId(), pageable).map(this::toResponse);
        }
        if (roles.contains(com.needbridge.backend.model.Role.VOLUNTEER)) {
            return allocationRepository.findVolunteerQueue(user.getId(), pageable).map(this::toResponse);
        }
        return Page.<AllocationResponse>empty(pageable);
    }

    public Page<AllocationResponse> getProviderAllocations(String providerId, int page, int size) {
        Page<Allocation> allocations = "ALL".equals(providerId)
                ? allocationRepository.findAll(PageRequest.of(page, size))
                : allocationRepository.findByProviderId(providerId, PageRequest.of(page, size));
        return allocations.map(this::toResponse);
    }

    public AllocationResponse getAllocation(String id) {
        Allocation allocation = allocationRepository.findById(id).orElse(null);
        if (allocation == null) return null;
        return toResponse(allocation);
    }

    @Transactional
    public AllocationResponse acceptAllocation(String id, String volunteerId) {
        Allocation allocation = allocationRepository.findById(id).orElseThrow(() -> new RuntimeException("Allocation not found"));
        if (allocation.getStatus() != Allocation.AllocationStatus.PENDING) {
            throw new RuntimeException("Allocation not in PENDING status");
        }

        allocation.setStatus(Allocation.AllocationStatus.ACCEPTED);
        allocation.setAcceptedAt(Instant.now());
        addHistory(allocation, Allocation.AllocationStatus.ACCEPTED.name(), volunteerId);
        if (volunteerId != null) {
            allocation.setVolunteerId(volunteerId);
        }
        allocation.setUpdatedAt(Instant.now());
        allocation = allocationRepository.save(allocation);

        publishAllocation("ALLOCATION_ACCEPTED", allocation, Map.of());
        notifyRequester(allocation, com.needbridge.backend.model.Notification.NotificationType.ALLOCATION_ACCEPTED,
                "Provider accepted your request",
                String.format("A provider accepted %d %s for your request.",
                        allocation.getQuantity(), allocation.getUnit() != null ? allocation.getUnit() : "units"));

        return toResponse(allocation);
    }

    @Transactional
    public AllocationResponse rejectAllocation(String id, String rejectionReason) {
        Allocation allocation = allocationRepository.findById(id).orElseThrow(() -> new RuntimeException("Allocation not found"));
        if (allocation.getStatus() != Allocation.AllocationStatus.PENDING) {
            throw new RuntimeException("Allocation not in PENDING status");
        }

        allocation.setStatus(Allocation.AllocationStatus.REJECTED);
        allocation.setRejectedAt(Instant.now());
        addHistory(allocation, Allocation.AllocationStatus.REJECTED.name(), "provider");
        allocation.setRejectionReason(rejectionReason);
        allocation.setUpdatedAt(Instant.now());
        allocation = allocationRepository.save(allocation);

        // Release the reservation atomically.
        Resource resource = adjustResource(allocation.getResourceId(),
                allocation.getQuantity(), -allocation.getQuantity(), 0);
        if (resource != null && resource.getReservedQuantity() <= 0) {
            resource.setStatus(Resource.ResourceAvailability.AVAILABLE);
            resourceRepository.save(resource);
        }

        publishAllocation("ALLOCATION_REJECTED", allocation, Map.of());
        notifyRequester(allocation, com.needbridge.backend.model.Notification.NotificationType.ALLOCATION_REJECTED,
                "Provider declined an allocation",
                String.format("An allocation of %d %s was declined. Other providers can still help.",
                        allocation.getQuantity(), allocation.getUnit() != null ? allocation.getUnit() : "units"));

        return toResponse(allocation);
    }

    public AllocationResponse dispatchAllocation(String id) {
        return dispatchAllocation(id, null);
    }

    @Transactional
    public AllocationResponse dispatchAllocation(String id, String actor) {
        Allocation allocation = allocationRepository.findById(id).orElseThrow(() -> new RuntimeException("Allocation not found"));
        // Backward compatible: ACCEPTED may still go straight to DISPATCHED. The
        // full route is ACCEPTED -> PICKED_UP -> IN_TRANSIT -> DISPATCHED.
        if (allocation.getStatus() != Allocation.AllocationStatus.ACCEPTED
                && allocation.getStatus() != Allocation.AllocationStatus.PICKED_UP
                && allocation.getStatus() != Allocation.AllocationStatus.IN_TRANSIT) {
            throw new RuntimeException("Allocation not in a dispatchable status");
        }

        allocation.setStatus(Allocation.AllocationStatus.DISPATCHED);
        allocation.setDispatchedAt(Instant.now());
        addHistory(allocation, Allocation.AllocationStatus.DISPATCHED.name(), actor);
        allocation.setUpdatedAt(Instant.now());
        allocation = allocationRepository.save(allocation);

        // Move reserved quantity to dispatched atomically.
        Resource resource = adjustResource(allocation.getResourceId(),
                0, -allocation.getQuantity(), allocation.getQuantity());
        if (resource != null && resource.getReservedQuantity() <= 0) {
            resource.setStatus(Resource.ResourceAvailability.DISPATCHED);
            resourceRepository.save(resource);
        }

        publishAllocation("RESOURCE_DISPATCHED", allocation, Map.of());
        notifyRequester(allocation, com.needbridge.backend.model.Notification.NotificationType.DELIVERY_DISPATCHED,
                "Delivery on the way",
                String.format("%d %s left the provider and is on the way.",
                        allocation.getQuantity(), allocation.getUnit() != null ? allocation.getUnit() : "units"));
        if (allocation.getVolunteerId() != null) {
            notifyVolunteer(allocation);
        }
        if (allocation.getVolunteerId() != null) {
            realtimePublisher.toUser(resolveUsername(allocation.getVolunteerId()),
                    "VOLUNTEER_ASSIGNED", allocation.getId(), "DISPATCHED",
                    Map.of("allocationId", allocation.getId(), "requestId", allocation.getRequestId(),
                            "quantity", allocation.getQuantity(), "unit", allocation.getUnit() == null ? "" : allocation.getUnit()));
        }

        return toResponse(allocation);
    }

    public AllocationResponse completeAllocation(String id) {
        return completeAllocation(id, null);
    }

    @Transactional
    public AllocationResponse completeAllocation(String id, String actor) {
        Allocation allocation = allocationRepository.findById(id).orElseThrow(() -> new RuntimeException("Allocation not found"));
        if (allocation.getStatus() != Allocation.AllocationStatus.DISPATCHED
                && allocation.getStatus() != Allocation.AllocationStatus.IN_TRANSIT) {
            throw new RuntimeException("Allocation not in DISPATCHED status");
        }

        allocation.setStatus(Allocation.AllocationStatus.COMPLETED);
        allocation.setCompletedAt(Instant.now());
        addHistory(allocation, Allocation.AllocationStatus.COMPLETED.name(), actor);
        allocation.setUpdatedAt(Instant.now());
        allocation = allocationRepository.save(allocation);

        // A completed delivery must be verified before the need is reduced.
        // Create the pending delivery record once, so repeated calls stay idempotent.
        boolean fulfilmentExists = fulfilmentRepository
                .findByRequestIdAndRequirementIdAndAllocationId(
                        allocation.getRequestId(), allocation.getRequirementId(), allocation.getId())
                .isPresent();
        if (!fulfilmentExists) {
            fulfilmentRepository.save(Fulfilment.builder()
                    .requestId(allocation.getRequestId())
                    .requirementId(allocation.getRequirementId())
                    .allocationId(allocation.getId())
                    .providerId(allocation.getProviderId())
                    .deliveredQuantity(0)
                    .unit(allocation.getUnit())
                    .status(Fulfilment.FulfilmentStatus.PENDING_DELIVERY)
                    .createdAt(Instant.now())
                    .build());
        }

        publishAllocation("DELIVERY_UPDATED", allocation, Map.of("deliveryState", "COMPLETED"));

        return toResponse(allocation);
    }

    /**
     * Moves a delivery through the extra lifecycle steps. The allowed changes
     * are fixed, so a caller cannot jump from PENDING to COMPLETED.
     */
    @Transactional
    public AllocationResponse updateDeliveryStatus(String id, String targetStatus, String actorUsername) {
        Allocation allocation = allocationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Allocation not found"));
        Allocation.AllocationStatus target;
        try {
            target = Allocation.AllocationStatus.valueOf(
                    targetStatus == null ? "" : targetStatus.trim().toUpperCase());
        } catch (Exception e) {
            throw new RuntimeException("Invalid status: " + targetStatus);
        }

        Allocation.AllocationStatus current = allocation.getStatus();
        boolean allowed = switch (current) {
            case ACCEPTED -> target == Allocation.AllocationStatus.PICKED_UP
                    || target == Allocation.AllocationStatus.DISPATCHED;
            case PICKED_UP -> target == Allocation.AllocationStatus.IN_TRANSIT
                    || target == Allocation.AllocationStatus.DISPATCHED;
            case IN_TRANSIT -> target == Allocation.AllocationStatus.DISPATCHED
                    || target == Allocation.AllocationStatus.COMPLETED;
            case DISPATCHED -> target == Allocation.AllocationStatus.COMPLETED;
            default -> false;
        };
        if (!allowed) {
            throw new RuntimeException("Status change " + current + " -> " + target + " is not allowed");
        }

        if (target == Allocation.AllocationStatus.DISPATCHED) {
            return dispatchAllocation(id, actorUsername);
        }
        if (target == Allocation.AllocationStatus.COMPLETED) {
            return completeAllocation(id, actorUsername);
        }

        allocation.setStatus(target);
        if (target == Allocation.AllocationStatus.PICKED_UP) {
            allocation.setPickedUpAt(Instant.now());
        }
        if (target == Allocation.AllocationStatus.IN_TRANSIT) {
            allocation.setInTransitAt(Instant.now());
        }
        allocation.setUpdatedAt(Instant.now());
        addHistory(allocation, target.name(), actorUsername);
        Allocation saved = allocationRepository.save(allocation);

        publishAllocation("DELIVERY_UPDATED", saved, Map.of("deliveryState", target.name()));
        return toResponse(saved);
    }

    /** Records a delivery proof file for an allocation. */
    @Transactional
    public AllocationResponse attachProof(String id, String fileName, String contentType, String actorUsername) {
        Allocation allocation = allocationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Allocation not found"));
        allocation.setProofFileName(fileName);
        allocation.setProofContentType(contentType);
        allocation.setUpdatedAt(Instant.now());
        addHistory(allocation, "PROOF_ADDED", actorUsername);
        Allocation saved = allocationRepository.save(allocation);

        try {
            fulfilmentRepository.findByRequestIdAndRequirementIdAndAllocationId(
                            saved.getRequestId(), saved.getRequirementId(), saved.getId())
                    .ifPresent(fulfilment -> {
                        fulfilment.setProofUrl("/api/v1/allocations/" + saved.getId() + "/proof");
                        fulfilment.setUpdatedAt(Instant.now());
                        fulfilmentRepository.save(fulfilment);
                    });
        } catch (Exception e) {
            log.warn("Proof link for allocation {} was not copied to the fulfilment: {}",
                    saved.getId(), e.getMessage());
        }

        publishAllocation("DELIVERY_UPDATED", saved, Map.of("proofUploaded", true));
        return toResponse(saved);
    }

    /** A volunteer or provider reports a delivery problem. */
    @Transactional
    public AllocationResponse reportProblem(String id, String problem, String actorUsername) {
        if (problem == null || problem.isBlank()) {
            throw new RuntimeException("A problem description is required");
        }
        Allocation allocation = allocationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Allocation not found"));
        allocation.setProblemReport(problem.trim());
        allocation.setUpdatedAt(Instant.now());
        addHistory(allocation, "PROBLEM_REPORTED", actorUsername);
        Allocation saved = allocationRepository.save(allocation);

        publishAllocation("DELIVERY_UPDATED", saved, Map.of("problemReported", true));
        return toResponse(saved);
    }

    /** The stored allocation record, used by the proof download endpoint. */
    public Allocation findEntity(String id) {
        return allocationRepository.findById(id).orElse(null);
    }

    private void addHistory(Allocation allocation, String status, String actor) {
        if (allocation.getStatusHistory() == null) {
            allocation.setStatusHistory(new java.util.ArrayList<>());
        }
        allocation.getStatusHistory().add(new Allocation.StatusEvent(status, Instant.now(),
                actor != null ? actor : "system"));
    }

    /** Saves a notification for the request owner. Never blocks the main action. */
    private void notifyRequester(Allocation allocation,
                                 com.needbridge.backend.model.Notification.NotificationType type,
                                 String title, String message) {
        try {
            requestRepository.findById(allocation.getRequestId())
                    .map(Request::getRequesterId)
                    .ifPresent(requesterId -> notificationService.createNotification(
                            requesterId, type, title, message, allocation.getRequestId(), "REQUEST"));
        } catch (Exception e) {
            log.warn("Requester notification for allocation {} failed: {}", allocation.getId(), e.getMessage());
        }
    }

    /** Tells the assigned volunteer that the delivery is ready. */
    private void notifyVolunteer(Allocation allocation) {
        try {
            notificationService.createNotification(allocation.getVolunteerId(),
                    com.needbridge.backend.model.Notification.NotificationType.DELIVERY_DISPATCHED,
                    "Delivery assigned to you",
                    String.format("Deliver %d %s for a verified request.",
                            allocation.getQuantity(), allocation.getUnit() != null ? allocation.getUnit() : "units"),
                    allocation.getId(), "ALLOCATION");
        } catch (Exception e) {
            log.warn("Volunteer notification for allocation {} failed: {}", allocation.getId(), e.getMessage());
        }
    }

    /** Sends an allocation event to every party allowed to see it. */
    private void publishAllocation(String eventType, Allocation allocation, Map<String, Object> extra) {
        Map<String, Object> payload = new java.util.HashMap<>(extra);
        payload.put("allocationId", allocation.getId());
        payload.put("requestId", allocation.getRequestId());
        payload.put("quantity", allocation.getQuantity());
        payload.put("unit", allocation.getUnit() != null ? allocation.getUnit() : "");
        payload.put("status", allocation.getStatus().name());

        String status = allocation.getStatus().name();
        realtimePublisher.toAdmin(eventType, allocation.getId(), status, payload);

        requestRepository.findById(allocation.getRequestId())
                .map(Request::getRequesterId)
                .map(this::resolveUsername)
                .ifPresent(username -> realtimePublisher.toUser(username, eventType, allocation.getId(), status, payload));

        realtimePublisher.toUser(resolveUsername(allocation.getProviderId()), eventType,
                allocation.getId(), status, payload);

        if (allocation.getVolunteerId() != null) {
            realtimePublisher.toUser(resolveUsername(allocation.getVolunteerId()), eventType,
                    allocation.getId(), status, payload);
        }
    }

    private String resolveUsername(String userId) {
        if (userId == null) return null;
        return userRepository.findById(userId)
                .map(com.needbridge.backend.model.User::getUsername)
                .orElse(null);
    }

    private AllocationResponse toResponse(Allocation allocation) {
        return AllocationResponse.builder()
                .id(allocation.getId())
                .requestId(allocation.getRequestId())
                .requirementId(allocation.getRequirementId())
                .resourceId(allocation.getResourceId())
                .providerId(allocation.getProviderId())
                .volunteerId(allocation.getVolunteerId())
                .quantity(allocation.getQuantity())
                .unit(allocation.getUnit())
                .status(allocation.getStatus().name())
                .acceptedAt(allocation.getAcceptedAt())
                .rejectedAt(allocation.getRejectedAt())
                .pickedUpAt(allocation.getPickedUpAt())
                .inTransitAt(allocation.getInTransitAt())
                .dispatchedAt(allocation.getDispatchedAt())
                .completedAt(allocation.getCompletedAt())
                .deliveryInstructions(allocation.getDeliveryInstructions())
                .pickupAddress(allocation.getPickupAddress())
                .deliveryAddress(allocation.getDeliveryAddress())
                .notes(allocation.getNotes())
                .rejectionReason(allocation.getRejectionReason())
                .proofUrl(allocation.getProofFileName() != null
                        ? "/api/v1/allocations/" + allocation.getId() + "/proof" : null)
                .problemReport(allocation.getProblemReport())
                .statusHistory(allocation.getStatusHistory() != null
                        ? allocation.getStatusHistory() : java.util.List.of())
                .build();
    }
}
