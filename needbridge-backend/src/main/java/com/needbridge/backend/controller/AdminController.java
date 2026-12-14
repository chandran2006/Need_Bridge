package com.needbridge.backend.controller;

import com.needbridge.backend.dto.AdminDtos.*;
import com.needbridge.backend.model.DuplicateGroup;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Resource;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.AdminService;
import com.needbridge.backend.service.EscalationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Admin APIs. SecurityConfig also requires ROLE_ADMIN for /api/v1/admin/**,
 * and this method-security rule protects the same endpoints a second way.
 */
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;
    private final EscalationService escalationService;
    private final RequestRepository requestRepository;
    private final UserRepository userRepository;
    private final JwtService jwtService;

    @org.springframework.beans.factory.annotation.Value("${app.unfulfilled.scan-enabled:true}")
    private boolean unfulfilledScanEnabled;

    @org.springframework.beans.factory.annotation.Value("${app.unfulfilled.scan-interval-ms:600000}")
    private long unfulfilledScanIntervalMs;

    @org.springframework.beans.factory.annotation.Value("${app.cors.allowed-origin-patterns:*}")
    private String[] allowedOriginPatterns;

    @org.springframework.beans.factory.annotation.Value("${AI_SERVICE_URL:}")
    private String aiServiceUrl;

    private boolean getAiServiceConfigured() {
        return aiServiceUrl != null && !aiServiceUrl.isBlank();
    }

    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboard(Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        try {
            DashboardResponse dashboard = adminService.getDashboardStats();
            return ResponseEntity.ok(dashboard);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/users")
    public ResponseEntity<?> getUsers(Authentication authentication,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size,
                                        @RequestParam(required = false) String role,
                                        @RequestParam(required = false) String verificationStatus) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        Page<UserSummary> users = adminService.getUsers(page, size, role, verificationStatus);
        return ResponseEntity.ok(Map.of(
                "content", users.getContent(),
                "page", users.getNumber(),
                "size", users.getSize(),
                "total_elements", users.getTotalElements(),
                "total_pages", users.getTotalPages()
        ));
    }

    @PatchMapping("/users/{id}/verification")
    public ResponseEntity<?> setUserVerification(Authentication authentication,
                                                 @PathVariable String id,
                                                 @RequestBody Map<String, Object> body) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        var admin = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (admin == null || !admin.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        Object verifiedValue = body.get("verified");
        if (!(verifiedValue instanceof Boolean verified)) {
            return ResponseEntity.badRequest().body(Map.of("error", "verified boolean is required"));
        }

        try {
            return ResponseEntity.ok(adminService.setUserVerification(id, verified));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/incidents")
    public ResponseEntity<?> getIncidents(Authentication authentication,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @RequestParam(required = false) String status) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        Page<IncidentSummary> incidents = adminService.getIncidents(page, size, status);
        return ResponseEntity.ok(Map.of(
                "content", incidents.getContent(),
                "page", incidents.getNumber(),
                "size", incidents.getSize(),
                "total_elements", incidents.getTotalElements(),
                "total_pages", incidents.getTotalPages()
        ));
    }

    @GetMapping("/requests")
    public ResponseEntity<?> getRequests(Authentication authentication,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) String priority,
                                          @RequestParam(required = false) String sortBy) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        Page<Request> requests = adminService.getRequests(page, size, status, priority, sortBy);
        return ResponseEntity.ok(Map.of(
                "content", requests.getContent(),
                "page", requests.getNumber(),
                "size", requests.getSize(),
                "total_elements", requests.getTotalElements(),
                "total_pages", requests.getTotalPages()
        ));
    }

    @GetMapping("/resources")
    public ResponseEntity<?> getResources(Authentication authentication,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) String status) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        Page<Resource> resources = adminService.getResources(page, size, category, status);
        return ResponseEntity.ok(Map.of(
                "content", resources.getContent(),
                "page", resources.getNumber(),
                "size", resources.getSize(),
                "total_elements", resources.getTotalElements(),
                "total_pages", resources.getTotalPages()
        ));
    }

    @GetMapping("/analytics")
    public ResponseEntity<?> getAnalytics(Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        AnalyticsResponse analytics = adminService.getAnalytics();
        return ResponseEntity.ok(analytics);
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<?> getAuditLogs(Authentication authentication,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @RequestParam(required = false) String resourceType) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        Page<AuditLogResponse> logs = adminService.getAuditLogs(page, size, resourceType);
        return ResponseEntity.ok(Map.of(
                "content", logs.getContent(),
                "page", logs.getNumber(),
                "size", logs.getSize(),
                "total_elements", logs.getTotalElements(),
                "total_pages", logs.getTotalPages()
        ));
    }

    @GetMapping("/escalations")
    public ResponseEntity<?> getEscalations(Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        return ResponseEntity.ok(Map.of("content", escalationService.getOpenEscalations()));
    }

    @PatchMapping("/requests/{id}/verify")
    public ResponseEntity<?> verifyRequest(@PathVariable String id,
                                            @RequestBody Map<String, Object> body,
                                            Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        Object verifiedValue = body.get("verified");
        if (verifiedValue == null) return ResponseEntity.badRequest().body(Map.of("error", "verified field required"));
        Boolean verified = verifiedValue instanceof Boolean b ? b : Boolean.valueOf(verifiedValue.toString());
        String reason = body.get("reason") != null ? body.get("reason").toString() : null;

        try {
            Request request = adminService.verifyRequest(id, verified, reason);
            return ResponseEntity.ok(Map.of(
                    "id", request.getId(),
                    "status", request.getStatus().name(),
                    "verificationStatus", request.getVerificationStatus(),
                    "verified", request.isVerified()
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/allocations")
    public ResponseEntity<?> getAllocations(Authentication authentication,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @RequestParam(required = false) String status) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        try {
            Page<com.needbridge.backend.model.Allocation> allocations =
                    adminService.getAllocations(page, size, status);
            return ResponseEntity.ok(Map.of(
                    "content", allocations.getContent(),
                    "page", allocations.getNumber(),
                    "size", allocations.getSize(),
                    "total_elements", allocations.getTotalElements(),
                    "total_pages", allocations.getTotalPages()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/fulfilments")
    public ResponseEntity<?> getFulfilments(Authentication authentication,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size,
                                            @RequestParam(required = false) String status) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        try {
            Page<com.needbridge.backend.model.Fulfilment> fulfilments =
                    adminService.getFulfilments(page, size, status);
            return ResponseEntity.ok(Map.of(
                    "content", fulfilments.getContent(),
                    "page", fulfilments.getNumber(),
                    "size", fulfilments.getSize(),
                    "total_elements", fulfilments.getTotalElements(),
                    "total_pages", fulfilments.getTotalPages()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Requests the duplicate detector flagged, with a searchable list. */
    @GetMapping("/duplicates")
    public ResponseEntity<?> getDuplicates(Authentication authentication,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        Page<Request> suspects = adminService.getSuspectedDuplicates(page, size);
        return ResponseEntity.ok(Map.of(
                "content", suspects.getContent(),
                "page", suspects.getNumber(),
                "size", suspects.getSize(),
                "total_elements", suspects.getTotalElements(),
                "total_pages", suspects.getTotalPages()));
    }

    /** Clears a duplicate flag after review. The request itself is never deleted. */
    @PostMapping("/duplicates/{id}/dismiss")
    public ResponseEntity<?> dismissDuplicate(@PathVariable String id, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        try {
            Request request = adminService.dismissDuplicate(id, authentication.getName());
            return ResponseEntity.ok(Map.of(
                    "id", request.getId(),
                    "duplicateSuspected", request.isDuplicateSuspected()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** CSV report for administrators only. The path is protected by ROLE_ADMIN. */
    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<String> exportCsv(Authentication authentication,
                                            @RequestParam String resource) {
        if (authentication == null) return ResponseEntity.status(401).build();
        try {
            String csv = adminService.exportCsv(resource);
            String safeName = resource.replaceAll("[^a-zA-Z0-9_-]", "");
            return ResponseEntity.ok()
                    .header("Content-Disposition",
                            "attachment; filename=needbridge-" + safeName + "-"
                                    + java.time.LocalDate.now() + ".csv")
                    .header("Cache-Control", "no-store")
                    .body(csv);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    /** Read-only view of the runtime settings an administrator may see. */
    @GetMapping("/settings")
    public ResponseEntity<?> getSettings(Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        return ResponseEntity.ok(Map.of(
                "unfulfilledScanEnabled", unfulfilledScanEnabled,
                "unfulfilledScanIntervalMs", unfulfilledScanIntervalMs,
                "allowedOriginPatterns", allowedOriginPatterns,
                "aiServiceConfigured", getAiServiceConfigured(),
                "proofUploadMaxBytes", 2 * 1024 * 1024));
    }

    @PatchMapping("/duplicates/{id}/review")
    public ResponseEntity<?> reviewDuplicate(@PathVariable String id,
                                               @RequestBody DuplicateReviewRequest request,
                                               Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        var user = userRepository.findByUsername(username).orElse(null);

        if (user == null || !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Admin access required"));
        }

        try {
            DuplicateGroup group = adminService.reviewDuplicate(id, request.getDecision(), request.getNotes(), user.getId());
            return ResponseEntity.ok(Map.of(
                    "id", group.getId(),
                    "status", group.getStatus().name(),
                    "reviewedBy", group.getReviewedBy(),
                    "reviewDecision", group.getReviewDecision(),
                    "reviewNotes", group.getReviewNotes()
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
