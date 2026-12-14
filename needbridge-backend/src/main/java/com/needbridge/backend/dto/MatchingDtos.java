package com.needbridge.backend.dto;

import com.needbridge.backend.model.Allocation;
import com.needbridge.backend.model.Resource;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

public class MatchingDtos {

    @Data
    public static class MatchRequest {
        String requestId;
        String requirementId;
    }

    @Data
    @Builder
    public static class MatchCandidate {
        String resourceId;
        String providerId;
        String category;
        String itemName;
        int availableQuantity;
        int distanceMeters;
        double matchScore;
        String matchReason;
        Instant expiryDate;
        boolean verified;
    }

    @Data
    @Builder
    public static class MatchResult {
        String requirementId;
        List<MatchCandidate> candidates;
        String explanation;
    }

    @Data
    public static class AllocationRequest {
        String requestId;
        String requirementId;
        String resourceId;
        int quantity;
        String volunteerId;
        String deliveryInstructions;
        String pickupAddress;
        String deliveryAddress;
    }

    @Data
    @Builder
    public static class AllocationResponse {
        String id;
        String requestId;
        String requirementId;
        String resourceId;
        String providerId;
        String volunteerId;
        int quantity;
        String unit;
        String status;
        Instant acceptedAt;
        Instant rejectedAt;
        Instant pickedUpAt;
        Instant inTransitAt;
        Instant dispatchedAt;
        Instant completedAt;
        String deliveryInstructions;
        String pickupAddress;
        String deliveryAddress;
        String notes;
        String rejectionReason;
        String proofUrl;
        String problemReport;
        List<Allocation.StatusEvent> statusHistory;
    }

    @Data
    public static class AllocationActionRequest {
        String volunteerId;
        String deliveryInstructions;
        String pickupAddress;
        String deliveryAddress;
    }

    @Data
    public static class AllocationRejectRequest {
        String rejectionReason;
    }

    @Data
    public static class CandidateDto {
        String requestId;
        String requestText;
        String title;
        String description;
        String category;
        String location;
    }

    @Data
    public static class DuplicateCandidate {
        private String requestId;
        private double similarityScore;
        private String similarityExplanation;
        private String reviewRecommendation;
        private String confidence;

        public DuplicateCandidate() {}

        public DuplicateCandidate(String requestId, double similarityScore,
                                 String similarityExplanation, String reviewRecommendation,
                                 String confidence) {
            this.requestId = requestId;
            this.similarityScore = similarityScore;
            this.similarityExplanation = similarityExplanation;
            this.reviewRecommendation = reviewRecommendation;
            this.confidence = confidence;
        }
    }

    @Data
    public static class DuplicateCheckRequest {
        private String requestText;
        private String category;
        private String location;
        private String requesterId;
        private List<CandidateDto> candidates;
        private Double threshold;
    }

    @Data
    public static class DuplicateCheckResponse {
        private List<DuplicateCandidate> candidates;
        private String explanation;
        private double threshold;
        private String modelUsed;
        private boolean semanticModelLoaded;
        private boolean fallbackUsed;

        public DuplicateCheckResponse() {}

        public DuplicateCheckResponse(List<DuplicateCandidate> candidates, String explanation,
                                     double threshold, String modelUsed,
                                     boolean semanticModelLoaded, boolean fallbackUsed) {
            this.candidates = candidates;
            this.explanation = explanation;
            this.threshold = threshold;
            this.modelUsed = modelUsed;
            this.semanticModelLoaded = semanticModelLoaded;
            this.fallbackUsed = fallbackUsed;
        }
    }
}
