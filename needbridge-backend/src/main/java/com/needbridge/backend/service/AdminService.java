package com.needbridge.backend.service;

import com.needbridge.backend.dto.AdminDtos.*;
import com.needbridge.backend.dto.MatchingDtos.AllocationResponse;
import com.needbridge.backend.model.*;
import com.needbridge.backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final RequestRepository requestRepository;
    private final ResourceRepository resourceRepository;
    private final AllocationRepository allocationRepository;
    private final FulfilmentRepository fulfillmentRepository;
    private final IncidentRepository incidentRepository;
    private final DuplicateGroupRepository duplicateGroupRepository;
    private final AuditLogRepository auditLogRepository;
    private final EscalationRecordRepository escalationRecordRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final com.needbridge.backend.realtime.RealtimePublisher realtimePublisher;

    public DashboardResponse getDashboardStats() {
        int unfulfilledCount = 0;
        for (Request request : requestRepository.findOpenRequests()) {
            if (request.getRequirements() != null) {
                for (Requirement req : request.getRequirements()) {
                    int fulfilled = req.getFulfilledQuantity() + req.getPartialDelivered();
                    if (req.getRequiredQuantity() > fulfilled) {
                        unfulfilledCount++;
                    }
                }
            }
        }

        long escalatedCount = escalationRecordRepository.findAll().stream()
                .filter(e -> e.getStatus() == EscalationRecord.EscalationStatus.OPEN)
                .count();

        return DashboardResponse.builder()
                .totalUsers((int) userRepository.count())
                .totalRequests((int) requestRepository.count())
                .criticalRequests((int) requestRepository.countByPriority(Request.Priority.CRITICAL))
                .highPriorityRequests((int) requestRepository.countByPriority(Request.Priority.HIGH))
                .availableResources((int) resourceRepository.countByStatusIn(
                        List.of(Resource.ResourceAvailability.AVAILABLE, Resource.ResourceAvailability.RESERVED)))
                .activeProviders((int) userRepository.countByRolesContaining(Role.RESOURCE_PROVIDER))
                .activeVolunteers((int) userRepository.countByRolesContaining(Role.VOLUNTEER))
                .fulfilledRequests((int) requestRepository.countByStatus(Request.RequestStatus.FULFILLED))
                .partiallyFulfilledRequests((int) requestRepository.countByStatus(Request.RequestStatus.PARTIALLY_FULFILLED))
                .unfulfilledRequests(unfulfilledCount)
                .pendingVerification((int) userRepository.countByVerificationStatus("PENDING"))
                .escalatedRequests((int) (escalatedCount > Integer.MAX_VALUE ? Integer.MAX_VALUE : escalatedCount))
                .build();
    }

    /**
     * Verifies or un-verifies a user. Verifying a provider also activates the provider profile,
     * which is required before the provider can register resources.
     */
    public UserSummary setUserVerification(String userId, boolean verified) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        user.setVerified(verified);
        user.setVerificationStatus(verified ? "VERIFIED" : "PENDING");

        if (user.getProviderProfile() != null) {
            user.getProviderProfile().setActive(verified);
            user.getProviderProfile().setVerificationStatus(user.getVerificationStatus());
        }

        if (auditLogRepository != null) {
            auditLogRepository.save(AuditLog.builder()
                    .action(verified ? "USER_VERIFIED" : "USER_UNVERIFIED")
                    .resourceType("USER")
                    .resourceId(user.getId())
                    .details(user.getUsername())
                    .createdAt(Instant.now())
                    .build());
        }

        user = userRepository.save(user);

        // Announce after the save, so a failed write never looks like a success.
        java.util.Map<String, Object> verificationPayload = new java.util.HashMap<>();
        verificationPayload.put("userId", user.getId());
        verificationPayload.put("username", user.getUsername());
        verificationPayload.put("verified", verified);
        verificationPayload.put("verificationStatus", user.getVerificationStatus());
        realtimePublisher.toAdmin("USER_VERIFICATION_UPDATED", user.getId(),
                user.getVerificationStatus(), verificationPayload);
        realtimePublisher.toUser(user.getUsername(), "USER_VERIFICATION_UPDATED", user.getId(),
                user.getVerificationStatus(), verificationPayload);

        UserSummary summary = new UserSummary();
        summary.setId(user.getId());
        summary.setUsername(user.getUsername());
        summary.setEmail(user.getEmail());
        summary.setRole(user.getRoles().isEmpty() ? "REQUESTER" : user.getRoles().get(0).name());
        summary.setVerificationStatus(user.getVerificationStatus());
        summary.setVerified(user.isVerified());
        summary.setCreatedAt(user.getCreatedAt() != null ? user.getCreatedAt().toString() : null);
        return summary;
    }

    public Page<UserSummary> getUsers(int page, int size, String role, String verificationStatus) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<User> users = userRepository.findAll(pageRequest);

        return users.map(user -> {
            UserSummary summary = new UserSummary();
            summary.setId(user.getId());
            summary.setUsername(user.getUsername());
            summary.setEmail(user.getEmail());
            summary.setRole(user.getRoles().isEmpty() ? "REQUESTER" : user.getRoles().get(0).name());
            summary.setVerificationStatus(user.getVerificationStatus());
            summary.setVerified(user.isVerified());
            summary.setCreatedAt(user.getCreatedAt() != null ? user.getCreatedAt().toString() : null);
            return summary;
        });
    }

    public Page<IncidentSummary> getIncidents(int page, int size, String status) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Incident> incidents = incidentRepository.findAll(pageRequest);

        return incidents.map(incident -> {
            IncidentSummary summary = new IncidentSummary();
            summary.setId(incident.getId());
            summary.setCode(incident.getCode());
            summary.setTitle(incident.getTitle());
            summary.setType(incident.getType());
            summary.setStatus(incident.getStatus());
            summary.setCreatedAt(incident.getCreatedAt() != null ? incident.getCreatedAt().toString() : null);
            return summary;
        });
    }

    /**
     * Blank filter values arrive from the UI as empty strings.
     * They mean "no filter", so they are normalised to null before enum parsing.
     */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public Page<Request> getRequests(int page, int size, String status, String priority, String sortBy) {
        status = blankToNull(status);
        priority = blankToNull(priority);
        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt");
        if (sortBy != null && !sortBy.isBlank()) {
            String[] parts = sortBy.split(":");
            Sort.Direction direction = parts.length > 1 && parts[1].equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC;
            sort = Sort.by(direction, parts[0]);
        }
        PageRequest pageRequest = PageRequest.of(page, size, sort);

        if (status != null && priority != null) {
            return requestRepository.findByStatusAndPriority(
                    Request.RequestStatus.valueOf(status),
                    Request.Priority.valueOf(priority),
                    pageRequest);
        } else if (status != null) {
            return requestRepository.findByStatus(Request.RequestStatus.valueOf(status), pageRequest);
        } else if (priority != null) {
            return requestRepository.findByPriority(Request.Priority.valueOf(priority), pageRequest);
        }
        return requestRepository.findAll(pageRequest);
    }

    public Page<Resource> getResources(int page, int size, String category, String status) {
        category = blankToNull(category);
        status = blankToNull(status);
        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt");
        PageRequest pageRequest = PageRequest.of(page, size, sort);

        if (category != null && status != null) {
            return resourceRepository.findByCategoryAndStatus(
                    category, Resource.ResourceAvailability.valueOf(status), pageRequest);
        } else if (category != null) {
            return resourceRepository.findByCategory(category, pageRequest);
        } else if (status != null) {
            return resourceRepository.findByStatus(Resource.ResourceAvailability.valueOf(status), pageRequest);
        }
        return resourceRepository.findAll(pageRequest);
    }

    public Page<AllocationResponse> getAllocationHistory(int page, int size, String status) {
        status = blankToNull(status);
        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt");
        PageRequest pageRequest = PageRequest.of(page, size, sort);

        if (status != null) {
            return allocationRepository.findByStatus(Allocation.AllocationStatus.valueOf(status), pageRequest)
                    .map(this::toAllocationResponse);
        }
        return allocationRepository.findAll(pageRequest).map(this::toAllocationResponse);
    }

    public AnalyticsResponse getAnalytics() {
        long totalRequests = requestRepository.count();
        long totalResources = resourceRepository.count();
        long totalAllocations = allocationRepository.count();

        int totalDelivered = 0;
        for (Fulfilment fulfillment : fulfillmentRepository.findAll()) {
            totalDelivered += fulfillment.getDeliveredQuantity();
        }

        int totalRequired = 0;
        for (Request request : requestRepository.findAll()) {
            if (request.getRequirements() != null) {
                for (Requirement req : request.getRequirements()) {
                    totalRequired += req.getRequiredQuantity();
                }
            }
        }

        return AnalyticsResponse.builder()
                .requestCountByStatus((int) totalRequests)
                .requestCountByCategory(0)
                .resourceCountByCategory((int) totalResources)
                .allocationCountByStatus((int) totalAllocations)
                .totalVerifiedDelivered(totalDelivered)
                .totalRequiredQuantity(totalRequired)
                .avgPriorityScore(0.0)
                .build();
    }

    public Page<AuditLogResponse> getAuditLogs(int page, int size, String resourceType) {
        Sort sort = Sort.by(Sort.Direction.DESC, "createdAt");
        PageRequest pageRequest = PageRequest.of(page, size, sort);

        Page<AuditLog> logs;
        if (resourceType != null && !resourceType.isBlank()) {
            logs = auditLogRepository.findByResourceType(resourceType, pageRequest);
        } else {
            Page<AuditLog> topLogs = new org.springframework.data.domain.PageImpl<>(
                    auditLogRepository.findTop100ByOrderByCreatedAtDesc(),
                    pageRequest,
                    auditLogRepository.count()
            );
            logs = topLogs;
        }

        return logs.map(log -> {
            AuditLogResponse response = new AuditLogResponse();
            response.setId(log.getId());
            response.setUserId(log.getUserId());
            response.setUsername(log.getUsername());
            response.setAction(log.getAction());
            response.setResourceType(log.getResourceType());
            response.setResourceId(log.getResourceId());
            response.setDetails(log.getDetails());
            response.setOutcome(log.getOutcome().name());
            response.setExplanation(log.getExplanation());
            response.setCreatedAt(log.getCreatedAt());
            return response;
        });
    }

    public Request verifyRequest(String requestId, boolean verified) {
        return verifyRequest(requestId, verified, null);
    }

    /**
     * Verifies or rejects a request. The events are published after the save,
     * so a database failure never produces a live event.
     */
    @Transactional
    public Request verifyRequest(String requestId, boolean verified, String reason) {
        Request request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));

        request.setVerified(verified);
        request.setVerificationStatus(verified ? "VERIFIED" : "REJECTED");
        request.setVerificationReason(reason);
        request.setUpdatedAt(Instant.now());

        if (verified) {
            request.setStatus(Request.RequestStatus.ACTIVE);
        }

        request = requestRepository.save(request);

        auditLogRepository.save(AuditLog.builder()
                .action(verified ? "REQUEST_VERIFIED" : "REQUEST_REJECTED")
                .resourceType("REQUEST")
                .resourceId(requestId)
                .details(reason)
                .outcome(AuditLog.AuditOutcome.SUCCESS)
                .createdAt(Instant.now())
                .build());

        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("requestId", request.getId());
        payload.put("title", request.getTitle());
        payload.put("verificationStatus", request.getVerificationStatus());
        payload.put("status", request.getStatus() != null ? request.getStatus().name() : null);
        payload.put("verified", verified);
        if (reason != null && !reason.isBlank()) {
            payload.put("reason", reason);
        }

        String eventType = verified ? "REQUEST_VERIFIED" : "REQUEST_REJECTED";
        realtimePublisher.toAdmin(eventType, requestId, request.getVerificationStatus(), payload);

        final Request savedRequest = request;
        userRepository.findById(savedRequest.getRequesterId())
                .map(User::getUsername)
                .ifPresent(username -> realtimePublisher.toUser(
                        username, eventType, savedRequest.getId(),
                        savedRequest.getVerificationStatus(), payload));

        Map<String, Object> publicPayload = Map.of(
                "requestId", request.getId(),
                "category", request.getCategory() != null ? request.getCategory() : "",
                "status", request.getStatus() != null ? request.getStatus().name() : "PENDING");
        realtimePublisher.toPublic(eventType, requestId, request.getVerificationStatus(), publicPayload);

        return request;
    }

    /** Allocation monitoring for the admin dashboard. */
    public Page<Allocation> getAllocations(int page, int size, String status) {
        org.springframework.data.domain.PageRequest pageRequest = org.springframework.data.domain.PageRequest.of(
                Math.max(0, page), clampSize(size),
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt"));
        if (status != null && !status.isBlank()) {
            try {
                return allocationRepository.findByStatus(
                        Allocation.AllocationStatus.valueOf(status.trim().toUpperCase()), pageRequest);
            } catch (Exception e) {
                throw new RuntimeException("Invalid allocation status: " + status);
            }
        }
        return allocationRepository.findAll(pageRequest);
    }

    /** Fulfilment monitoring for the admin dashboard. */
    public Page<Fulfilment> getFulfilments(int page, int size, String status) {
        org.springframework.data.domain.PageRequest pageRequest = org.springframework.data.domain.PageRequest.of(
                Math.max(0, page), clampSize(size),
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt"));
        if (status != null && !status.isBlank()) {
            try {
                return fulfillmentRepository.findByStatus(
                        Fulfilment.FulfilmentStatus.valueOf(status.trim().toUpperCase()), pageRequest);
            } catch (Exception e) {
                throw new RuntimeException("Invalid fulfilment status: " + status);
            }
        }
        return fulfillmentRepository.findAll(pageRequest);
    }

    /** Requests the duplicate detector flagged. */
    public Page<Request> getSuspectedDuplicates(int page, int size) {
        return requestRepository.findByDuplicateSuspectedTrue(
                org.springframework.data.domain.PageRequest.of(Math.max(0, page), clampSize(size),
                        org.springframework.data.domain.Sort.by(
                                org.springframework.data.domain.Sort.Direction.DESC, "createdAt")));
    }

    /** Clears the duplicate flag after an administrator review. The request is never deleted. */
    @Transactional
    public Request dismissDuplicate(String requestId, String adminUsername) {
        Request request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));
        request.setDuplicateSuspected(false);
        request.setUpdatedAt(Instant.now());
        Request saved = requestRepository.save(request);

        auditLogRepository.save(com.needbridge.backend.model.AuditLog.builder()
                .username(adminUsername)
                .action("DISMISS_DUPLICATE")
                .resourceType("REQUEST")
                .resourceId(requestId)
                .details("Duplicate flag cleared after review")
                .outcome(com.needbridge.backend.model.AuditLog.AuditOutcome.SUCCESS)
                .createdAt(Instant.now())
                .build());

        realtimePublisher.toAdmin("DUPLICATE_REVIEWED", requestId, "REVIEWED",
                Map.of("requestId", requestId, "decision", "DISMISSED"));
        return saved;
    }

    /** CSV export for the admin reports. Only the listed resources are allowed. */
    public String exportCsv(String resource) {
        org.springframework.data.domain.PageRequest pageRequest = org.springframework.data.domain.PageRequest.of(
                0, 5000, org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Direction.DESC, "createdAt"));
        StringBuilder csv = new StringBuilder();

        switch (resource == null ? "" : resource.trim().toLowerCase()) {
            case "requests" -> {
                csv.append("id,title,category,priority,status,verificationStatus,requesterId,location,createdAt\n");
                requestRepository.findAll(pageRequest).forEach(request -> csv.append(row(
                        request.getId(), request.getTitle(), request.getCategory(),
                        request.getPriority(), request.getStatus(), request.getVerificationStatus(),
                        request.getRequesterId(), request.getLocationDescription(), request.getCreatedAt())));
            }
            case "allocations" -> {
                csv.append("id,requestId,providerId,volunteerId,quantity,unit,status,createdAt\n");
                allocationRepository.findAll(pageRequest).forEach(allocation -> csv.append(row(
                        allocation.getId(), allocation.getRequestId(), allocation.getProviderId(),
                        allocation.getVolunteerId(), allocation.getQuantity(), allocation.getUnit(),
                        allocation.getStatus(), allocation.getCreatedAt())));
            }
            case "fulfilments" -> {
                csv.append("id,requestId,allocationId,providerId,deliveredQuantity,unit,status,confirmedBy,confirmationTimestamp\n");
                fulfillmentRepository.findAll(pageRequest).forEach(fulfilment -> csv.append(row(
                        fulfilment.getId(), fulfilment.getRequestId(), fulfilment.getAllocationId(),
                        fulfilment.getProviderId(), fulfilment.getDeliveredQuantity(), fulfilment.getUnit(),
                        fulfilment.getStatus(), fulfilment.getConfirmedBy(), fulfilment.getConfirmationTimestamp())));
            }
            default -> throw new RuntimeException("Unknown export resource: " + resource);
        }
        return csv.toString();
    }

    private int clampSize(int size) {
        return Math.min(Math.max(size, 1), 100);
    }

    /** One CSV row. Every value is quoted, so a comma or quote in data is safe. */
    private String row(Object... values) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) line.append(',');
            String value = values[i] == null ? "" : String.valueOf(values[i]);
            line.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        return line.append('\n').toString();
    }

    @Transactional
    public DuplicateGroup reviewDuplicate(String id, String decision, String notes, String reviewerId) {
        DuplicateGroup group = duplicateGroupRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Duplicate group not found"));

        group.setStatus(DuplicateGroup.DuplicateStatus.FLAGGED);
        group.setReviewedBy(reviewerId);
        group.setReviewedAt(Instant.now());
        group.setReviewDecision(decision);
        group.setReviewNotes(notes);

        group = duplicateGroupRepository.save(group);

        // One event channel only: /topic/admin/events. The old /topic/duplicates
        // channel had no subscriber, so administrators never saw the result.
        realtimePublisher.toAdmin("DUPLICATE_REVIEWED", id,
                group.getStatus() != null ? group.getStatus().name() : "REVIEWED",
                Map.of("duplicateId", id, "decision", decision == null ? "" : decision));

        return group;
    }

    private AllocationResponse toAllocationResponse(Allocation allocation) {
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
                .dispatchedAt(allocation.getDispatchedAt())
                .completedAt(allocation.getCompletedAt())
                .deliveryInstructions(allocation.getDeliveryInstructions())
                .pickupAddress(allocation.getPickupAddress())
                .deliveryAddress(allocation.getDeliveryAddress())
                .notes(allocation.getNotes())
                .rejectionReason(allocation.getRejectionReason())
                .build();
    }
}
