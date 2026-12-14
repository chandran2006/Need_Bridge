package com.needbridge.backend.controller;

import com.needbridge.backend.dto.FulfilmentDtos.UnfulfilledResponse;
import com.needbridge.backend.dto.RequestDtos.*;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.model.Allocation;
import com.needbridge.backend.model.AuditLog;
import com.needbridge.backend.repository.AllocationRepository;
import com.needbridge.backend.repository.AuditLogRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.AuditLogService;
import com.needbridge.backend.service.DuplicateDetectionService;
import com.needbridge.backend.service.FulfilmentService;
import com.needbridge.backend.service.PriorityAssessmentService;
import com.needbridge.backend.service.RequestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/requests")
@RequiredArgsConstructor
public class RequestController {

    private final RequestService requestService;
    private final PriorityAssessmentService priorityAssessmentService;
    private final DuplicateDetectionService duplicateDetectionService;
    private final AuditLogService auditLogService;
    private final FulfilmentService fulfilmentService;
    private final UserRepository userRepository;
    private final AllocationRepository allocationRepository;
    private final AuditLogRepository auditLogRepository;
    private final JwtService jwtService;

    @PostMapping
    @PreAuthorize("hasAnyRole('REQUESTER','ADMIN','VOLUNTEER')")
    public ResponseEntity<?> createRequest(@Valid @RequestBody CreateRequestRequest requestDto, Authentication authentication) {
        if (authentication == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));
        }
        try {
            Request created = requestService.createRequest(authentication, requestDto);
            auditLogService.log(authentication, "CREATE_REQUEST", "REQUEST", created.getId(), "Request created");
            return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(created));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<?> getRequests(Authentication authentication,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) String sort) {
        if (authentication == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));

        User user = getCurrentUser(authentication);
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "User not found"));

        if (user.getRoles().contains(Role.ADMIN)) {
            Page<Request> requestPage;
            Sort sortObj = parseSort(sort);
            if (status != null) {
                requestPage = requestService.findByStatus(Request.RequestStatus.valueOf(status), PageRequest.of(page, size, sortObj));
            } else {
                requestPage = requestService.findAll(PageRequest.of(page, size, sortObj));
            }
            List<RequestResponse> content = requestPage.getContent().stream().map(this::toResponse).toList();
            return ResponseEntity.ok(PaginatedResponse.<RequestResponse>builder()
                    .content(content)
                    .page(requestPage.getNumber())
                    .size(requestPage.getSize())
                    .totalElements(requestPage.getTotalElements())
                    .totalPages(requestPage.getTotalPages())
                    .first(requestPage.isFirst())
                    .last(requestPage.isLast())
                    .build());
        } else {
            Page<Request> requestPage = requestService.findByRequesterId(user.getId(), PageRequest.of(page, size, parseSort(sort)));
            List<RequestResponse> content = requestPage.getContent().stream().map(this::toResponse).toList();
            return ResponseEntity.ok(PaginatedResponse.<RequestResponse>builder()
                    .content(content)
                    .page(requestPage.getNumber())
                    .size(requestPage.getSize())
                    .totalElements(requestPage.getTotalElements())
                    .totalPages(requestPage.getTotalPages())
                    .first(requestPage.isFirst())
                    .last(requestPage.isLast())
                    .build());
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getRequest(@PathVariable String id, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));
        Request request = requestService.findById(id);
        if (request == null) return ResponseEntity.notFound().build();
        User user = getCurrentUser(authentication);
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "User not found"));
        boolean authorized = user.getRoles().contains(Role.ADMIN)
                || user.getId().equals(request.getRequesterId())
                || isAllocationParty(id, user.getId());
        if (!authorized) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Not authorized"));
        }
        return ResponseEntity.ok(toResponse(request));
    }

    /**
     * A provider or volunteer may read the request it is working on.
     * Any other user keeps getting 403.
     */
    private boolean isAllocationParty(String requestId, String userId) {
        if (requestId == null || userId == null) return false;
        return allocationRepository.findByRequestId(requestId, PageRequest.of(0, 200)).getContent().stream()
                .anyMatch(allocation -> userId.equals(allocation.getProviderId())
                        || userId.equals(allocation.getVolunteerId()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('REQUESTER','ADMIN')")
    public ResponseEntity<?> updateRequest(@PathVariable String id, @Valid @RequestBody UpdateRequestRequest update, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));
        User user = getCurrentUser(authentication);
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "User not found"));
        Request request = requestService.findById(id);
        if (request == null) return ResponseEntity.notFound().build();
        if (!user.getRoles().contains(Role.ADMIN) && !user.getId().equals(request.getRequesterId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Not authorized"));
        }
        try {
            Request updated = requestService.updateRequest(id, update);
            auditLogService.log(authentication, "UPDATE_REQUEST", "REQUEST", id, "Request updated");
            return ResponseEntity.ok(toResponse(updated));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('REQUESTER','ADMIN')")
    public ResponseEntity<?> updateStatus(@PathVariable String id, @RequestBody StatusUpdateRequest statusUpdate, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));
        User user = getCurrentUser(authentication);
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "User not found"));
        Request request = requestService.findById(id);
        if (request == null) return ResponseEntity.notFound().build();
        if (!user.getRoles().contains(Role.ADMIN) && !user.getId().equals(request.getRequesterId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Not authorized"));
        }
        try {
            Request updated = requestService.updateStatus(id, statusUpdate.getStatus());
            auditLogService.log(authentication, "UPDATE_REQUEST_STATUS", "REQUEST", id, "Status changed to " + statusUpdate.getStatus());
            return ResponseEntity.ok(toResponse(updated));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * The provider opportunity feed: open requests this provider can serve with
     * the stock it still has. Admin may call it too, but sees an empty feed
     * because the feed is built from the caller's own inventory.
     */
    @GetMapping("/available")
    @PreAuthorize("hasAnyRole('RESOURCE_PROVIDER','ADMIN')")
    public ResponseEntity<?> getAvailableRequests(Authentication authentication,
                                                  @RequestParam(required = false) Double maxDistanceMeters) {
        if (authentication == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));
        User user = getCurrentUser(authentication);
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "User not found"));

        List<AvailableRequestResponse> feed = requestService.findAvailableForProvider(
                user.getId(), maxDistanceMeters);
        return ResponseEntity.ok(Map.of(
                "content", feed,
                "total_elements", feed.size()));
    }

    /**
     * Delivery tracking for one request: the allocations and the delivery
     * records. Only an admin, the request owner or a party of an allocation on
     * this request may read it. No phone number and no volunteer contact data.
     */
    @GetMapping("/{id}/deliveries")
    public ResponseEntity<?> getRequestDeliveries(@PathVariable String id, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));
        User user = getCurrentUser(authentication);
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "User not found"));

        Request request = requestService.findById(id);
        if (request == null) return ResponseEntity.notFound().build();

        boolean authorized = user.getRoles().contains(Role.ADMIN)
                || user.getId().equals(request.getRequesterId())
                || isAllocationParty(id, user.getId());
        if (!authorized) return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Not authorized"));

        List<Map<String, Object>> allocations = allocationRepository
                .findByRequestId(id, PageRequest.of(0, 100))
                .getContent()
                .stream()
                .map(this::toAllocationView)
                .toList();

        return ResponseEntity.ok(Map.of(
                "requestId", id,
                "status", request.getStatus() != null ? request.getStatus().name() : "PENDING",
                "requirements", request.getRequirements() != null ? request.getRequirements() : List.of(),
                "allocations", allocations,
                "fulfilments", fulfilmentService.getByRequestId(id, 0, 100).getContent()));
    }

    private Map<String, Object> toAllocationView(Allocation allocation) {
        Map<String, Object> view = new HashMap<>();
        view.put("id", allocation.getId());
        view.put("providerId", allocation.getProviderId());
        view.put("volunteerId", allocation.getVolunteerId());
        view.put("quantity", allocation.getQuantity());
        view.put("unit", allocation.getUnit());
        view.put("status", allocation.getStatus() != null ? allocation.getStatus().name() : "PENDING");
        view.put("acceptedAt", allocation.getAcceptedAt());
        view.put("dispatchedAt", allocation.getDispatchedAt());
        view.put("completedAt", allocation.getCompletedAt());
        view.put("deliveryInstructions", allocation.getDeliveryInstructions());
        view.put("pickupAddress", allocation.getPickupAddress());
        view.put("deliveryAddress", allocation.getDeliveryAddress());
        return view;
    }

    @GetMapping("/urgent")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getUrgentRequests(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        List<Request> requests = requestService.findUrgentRequests();
        List<RequestResponse> content = requests.stream().map(this::toResponse).toList();
        return ResponseEntity.ok(PaginatedResponse.<RequestResponse>builder()
                .content(content)
                .page(page)
                .size(size)
                .totalElements(content.size())
                .totalPages(1)
                .first(true)
                .last(true)
                .build());
    }

    @GetMapping("/unfulfilled")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getUnfulfilledRequests(@RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        List<UnfulfilledResponse> unfulfilled = requestService.findUnfulfilledRequests();
        int total = unfulfilled.size();
        int from = page * size;
        int to = Math.min(from + size, total);
        List<UnfulfilledResponse> content;
        if (from >= total) {
            content = List.of();
        } else {
            content = unfulfilled.subList(from, to);
        }
        return ResponseEntity.ok(PaginatedResponse.<UnfulfilledResponse>builder()
                .content(content)
                .page(page)
                .size(size)
                .totalElements(total)
                .totalPages((int) Math.ceil((double) total / size))
                .first(page == 0)
                .last(from >= total)
                .build());
    }

    /** Real audit history for one request, oldest first. */
    @GetMapping("/{id}/history")
    public ResponseEntity<?> getRequestHistory(@PathVariable String id, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Not authenticated"));
        User user = getCurrentUser(authentication);
        if (user == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "User not found"));
        Request request = requestService.findById(id);
        if (request == null) return ResponseEntity.notFound().build();
        boolean authorized = user.getRoles().contains(Role.ADMIN)
                || user.getId().equals(request.getRequesterId())
                || isAllocationParty(id, user.getId());
        if (!authorized) return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Not authorized"));

        List<Map<String, Object>> history = auditLogRepository
                .findByResourceTypeAndResourceIdOrderByCreatedAtAsc("REQUEST", id)
                .stream()
                .map(this::toHistoryEntry)
                .toList();

        return ResponseEntity.ok(Map.of(
                "id", id,
                "status", request.getStatus() != null ? request.getStatus().name() : "PENDING",
                "statusHistory", history));
    }

    private Map<String, Object> toHistoryEntry(AuditLog log) {
        Map<String, Object> entry = new HashMap<>();
        entry.put("action", log.getAction());
        entry.put("details", log.getDetails() != null ? log.getDetails() : "");
        entry.put("username", log.getUsername() != null ? log.getUsername() : "");
        entry.put("createdAt", log.getCreatedAt());
        return entry;
    }

    private User getCurrentUser(Authentication authentication) {
        return userRepository.findByUsername(authentication.getName()).orElse(null);
    }

    private RequestResponse toResponse(Request request) {
        return RequestResponse.builder()
                .id(request.getId())
                .requesterId(request.getRequesterId())
                .title(request.getTitle())
                .description(request.getDescription())
                .requirements(request.getRequirements())
                .category(request.getCategory())
                .locationDescription(request.getLocationDescription())
                .longitude(request.getLocation() != null ? request.getLocation().getX() : null)
                .latitude(request.getLocation() != null ? request.getLocation().getY() : null)
                .priority(request.getPriority())
                .priorityScore(request.getPriorityScore())
                .priorityExplanation(request.getPriorityExplanation())
                .aiConfidence(request.getAiConfidence())
                .aiExplanation(request.getAiExplanation())
                .status(request.getStatus())
                .verificationStatus(request.getVerificationStatus())
                .createdAt(request.getCreatedAt())
                .updatedAt(request.getUpdatedAt())
                .duplicateSuspected(request.isDuplicateSuspected())
                .duplicateReason(request.getDuplicateReason())
                .duplicateCandidates(request.getDuplicateCandidates())
                .build();
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] parts = sort.split(":");
        Sort.Direction direction = parts.length > 1 && parts[1].equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC;
        return Sort.by(direction, parts[0]);
    }
}
