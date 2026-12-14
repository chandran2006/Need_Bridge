package com.needbridge.backend.service;

import com.needbridge.backend.dto.FulfilmentDtos.*;
import com.needbridge.backend.model.Allocation;
import com.needbridge.backend.model.Fulfilment;
import com.needbridge.backend.model.Notification;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class FulfilmentService {

    private final FulfilmentRepository fulfilmentRepository;
    private final AllocationRepository allocationRepository;
    private final RequestRepository requestRepository;
    private final ResourceRepository resourceRepository;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;
    private final com.needbridge.backend.realtime.RealtimePublisher realtimePublisher;

    @Transactional
    public FulfilmentResponse confirmDelivery(Authentication authentication, String fulfilmentId, ConfirmFulfilmentRequest request) {
        Fulfilment fulfilment = fulfilmentRepository.findById(fulfilmentId).orElseThrow(() -> new RuntimeException("Fulfilment not found"));
        if (fulfilment.getStatus() == Fulfilment.FulfilmentStatus.CONFIRMED) {
            throw new RuntimeException("Already confirmed");
        }
        if (request.getDeliveredQuantity() < 0) {
            throw new RuntimeException("Delivered quantity cannot be negative");
        }

        String username = authentication.getName();
        userRepository.findByUsername(username).orElseThrow(() -> new RuntimeException("User not found"));

        fulfilment.setDeliveredQuantity(request.getDeliveredQuantity());
        fulfilment.setProofUrl(request.getProofUrl());
        fulfilment.setStatus(Fulfilment.FulfilmentStatus.DELIVERED);
        fulfilment.setNotes(request.getNotes());
        fulfilment.setConfirmedBy(username);
        fulfilment.setConfirmationTimestamp(Instant.now());
        fulfilment.setUpdatedAt(Instant.now());
        fulfilment = fulfilmentRepository.save(fulfilment);

        // Verified delivery increases the resource verified delivered quantity.
        if (fulfilment.getAllocationId() != null) {
            Allocation allocation = allocationRepository.findById(fulfilment.getAllocationId()).orElse(null);
            if (allocation != null) {
                Resource resource = resourceRepository.findById(allocation.getResourceId()).orElse(null);
                if (resource != null) {
                    resource.setVerifiedDeliveredQuantity(
                            resource.getVerifiedDeliveredQuantity() + request.getDeliveredQuantity());
                    resourceRepository.save(resource);
                }
            }
        }

        // Recompute the requirement from verified fulfilments only. This keeps the
        // outstanding quantity correct and makes repeated confirmations idempotent.
        final String requirementId = fulfilment.getRequirementId();
        Request req = requestRepository.findById(fulfilment.getRequestId()).orElse(null);
        if (req != null && req.getRequirements() != null) {
            Optional<Requirement> reqOpt = req.getRequirements().stream()
                    .filter(r -> r.getId() != null && r.getId().equals(requirementId))
                    .findFirst();
            if (reqOpt.isPresent()) {
                Requirement requirement = reqOpt.get();
                int verified = fulfilmentRepository.findByRequestIdAndRequirementId(req.getId(), requirementId)
                        .stream()
                        .filter(f -> f.getStatus() == Fulfilment.FulfilmentStatus.DELIVERED
                                || f.getStatus() == Fulfilment.FulfilmentStatus.CONFIRMED)
                        .mapToInt(Fulfilment::getDeliveredQuantity)
                        .sum();
                requirement.setFulfilledQuantity(verified);

                boolean allFulfilled = req.getRequirements().stream()
                        .allMatch(r -> r.getFulfilledQuantity() >= r.getRequiredQuantity());
                if (allFulfilled) {
                    req.setStatus(Request.RequestStatus.FULFILLED);
                } else if (verified > 0) {
                    req.setStatus(Request.RequestStatus.PARTIALLY_FULFILLED);
                }
                req.setUpdatedAt(Instant.now());
                requestRepository.save(req);
            }
        }

        Map<String, Object> payload = Map.of(
                "fulfilmentId", fulfilment.getId(),
                "requestId", fulfilment.getRequestId(),
                "requirementId", fulfilment.getRequirementId() != null ? fulfilment.getRequirementId() : "",
                "deliveredQuantity", fulfilment.getDeliveredQuantity(),
                "status", fulfilment.getStatus().name());

        final String fulfilmentRequestId = fulfilment.getRequestId();
        realtimePublisher.toAdmin("DELIVERY_VERIFIED", fulfilment.getId(), "DELIVERED", payload);
        if (req != null) {
            userRepository.findById(req.getRequesterId())
                    .map(User::getUsername)
                    .ifPresent(ownerUsername -> realtimePublisher.toUser(
                            ownerUsername, "FULFILMENT_UPDATED", fulfilmentRequestId,
                            req.getStatus() != null ? req.getStatus().name() : "UPDATED", payload));
            Map<String, Object> publicPayload = Map.of(
                    "requestId", req.getId(),
                    "category", req.getCategory() != null ? req.getCategory() : "",
                    "status", req.getStatus() != null ? req.getStatus().name() : "PENDING");
            realtimePublisher.toPublic("FULFILMENT_UPDATED", req.getId(),
                    req.getStatus() != null ? req.getStatus().name() : "UPDATED", publicPayload);

            try {
                notificationService.createNotification(req.getRequesterId(),
                        Notification.NotificationType.DELIVERY_COMPLETED,
                        "Delivery verified",
                        String.format("%d %s verified for your request.",
                                fulfilment.getDeliveredQuantity(),
                                fulfilment.getUnit() != null ? fulfilment.getUnit() : "units"),
                        req.getId(), "REQUEST");
            } catch (Exception e) {
                log.warn("Requester notification for fulfilment {} failed: {}",
                        fulfilment.getId(), e.getMessage());
            }
        }
        realtimePublisher.toUser(resolveUsername(fulfilment.getProviderId()),
                "FULFILMENT_UPDATED", fulfilment.getRequestId(), "DELIVERED", payload);

        return toResponse(fulfilment);
    }

    public FulfilmentResponse getById(String id) {
        return fulfilmentRepository.findById(id).map(this::toResponse).orElse(null);
    }

    public Page<FulfilmentResponse> getByRequestId(String requestId, int page, int size) {
        Page<Fulfilment> fulfilments = fulfilmentRepository.findByRequestId(requestId, PageRequest.of(page, size));
        return fulfilments.map(this::toResponse);
    }

    public Page<FulfilmentResponse> getByProviderId(String providerId, int page, int size) {
        Page<Fulfilment> fulfilments = fulfilmentRepository.findByProviderId(providerId, PageRequest.of(page, size));
        return fulfilments.map(this::toResponse);
    }

    public List<FulfilmentResponse> getUnfulfilledFulfilments() {
        return fulfilmentRepository.findAll().stream()
                .filter(f -> f.getStatus() == Fulfilment.FulfilmentStatus.PENDING_DELIVERY ||
                        f.getStatus() == Fulfilment.FulfilmentStatus.DELIVERED && f.getDeliveredQuantity() < getRequiredQuantity(f))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public List<OverdueResponse> getOverdueFulfilments() {
        Instant threshold = Instant.now().minusSeconds(86400 * 3); // 3 days
        List<Fulfilment> overdue = fulfilmentRepository.findByStatusAndUpdatedAtBefore(
                Fulfilment.FulfilmentStatus.DELIVERED, threshold);

        return overdue.stream()
                .filter(f -> f.getDeliveredQuantity() < getRequiredQuantity(f))
                .map(f -> {
                    Request req = requestRepository.findById(f.getRequestId()).orElse(null);
                    if (req != null) {
                        Optional<Requirement> reqOpt = req.getRequirements().stream()
                                .filter(r -> r.getId().equals(f.getRequirementId()))
                                .findFirst();
                        int required = reqOpt.map(Requirement::getRequiredQuantity).orElse(0);
                        int delivered = f.getDeliveredQuantity();
                        return OverdueResponse.builder()
                                .requestId(f.getRequestId())
                                .requirementId(f.getRequirementId())
                                .unfulfilledQuantity(required - delivered)
                                .category(reqOpt.map(Requirement::getCategory).orElse(""))
                                .createdDateTime(req.getCreatedAt())
                                .lastActivity(f.getUpdatedAt())
                                .build();
                    }
                    return null;
                })
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toList());
    }

    private String resolveUsername(String userId) {
        if (userId == null) return null;
        return userRepository.findById(userId).map(User::getUsername).orElse(null);
    }

    private int getRequiredQuantity(Fulfilment fulfilment) {
        Request req = requestRepository.findById(fulfilment.getRequestId()).orElse(null);
        if (req != null) {
            return req.getRequirements().stream()
                    .filter(r -> r.getId().equals(fulfilment.getRequirementId()))
                    .map(Requirement::getRequiredQuantity)
                    .findFirst()
                    .orElse(0);
        }
        return 0;
    }

    private FulfilmentResponse toResponse(Fulfilment fulfilment) {
        return FulfilmentResponse.builder()
                .id(fulfilment.getId())
                .requestId(fulfilment.getRequestId())
                .requirementId(fulfilment.getRequirementId())
                .allocationId(fulfilment.getAllocationId())
                .providerId(fulfilment.getProviderId())
                .deliveredQuantity(fulfilment.getDeliveredQuantity())
                .unit(fulfilment.getUnit())
                .status(fulfilment.getStatus().name())
                .proofUrl(fulfilment.getProofUrl())
                .confirmedBy(fulfilment.getConfirmedBy())
                .confirmationTimestamp(fulfilment.getConfirmationTimestamp())
                .notes(fulfilment.getNotes())
                .createdAt(fulfilment.getCreatedAt())
                .updatedAt(fulfilment.getUpdatedAt())
                .build();
    }
}
