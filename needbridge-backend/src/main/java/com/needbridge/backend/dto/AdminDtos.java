package com.needbridge.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

public class AdminDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DashboardResponse {
        private int totalUsers;
        private int totalRequests;
        private int criticalRequests;
        private int highPriorityRequests;
        private int availableResources;
        private int activeProviders;
        private int activeVolunteers;
        private int fulfilledRequests;
        private int partiallyFulfilledRequests;
        private int unfulfilledRequests;
        private int pendingVerification;
        private int escalatedRequests;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserSummary {
        private String id;
        private String username;
        private String email;
        private String role;
        private String verificationStatus;
        private boolean verified;
        private String createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IncidentSummary {
        private String id;
        private String code;
        private String title;
        private String type;
        private String status;
        private String createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnalyticsResponse {
        private int requestCountByStatus;
        private int requestCountByCategory;
        private int resourceCountByCategory;
        private int allocationCountByStatus;
        private int totalVerifiedDelivered;
        private int totalRequiredQuantity;
        private double avgPriorityScore;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AuditLogResponse {
        private String id;
        private String userId;
        private String username;
        private String action;
        private String resourceType;
        private String resourceId;
        private String details;
        private String outcome;
        private String explanation;
        private Instant createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DuplicateReviewRequest {
        private String decision;
        private String notes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DuplicateReviewResponse {
        private String id;
        private String primaryRequestId;
        private List<String> candidateRequestIds;
        private double similarityScore;
        private String similarityReason;
        private String aiContext;
        private String status;
        private String reviewedBy;
        private Instant reviewedAt;
        private String reviewDecision;
        private String reviewNotes;
    }
}
