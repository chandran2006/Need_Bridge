package com.needbridge.backend.dto;

import com.needbridge.backend.model.Fulfilment;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

public class FulfilmentDtos {

    @Data
    public static class ConfirmFulfilmentRequest {
        int deliveredQuantity;
        String proofUrl;
        String notes;
    }

    @Data
    @Builder
    public static class FulfilmentResponse {
        String id;
        String requestId;
        String requirementId;
        String allocationId;
        String providerId;
        int deliveredQuantity;
        String unit;
        String status;
        String proofUrl;
        String confirmedBy;
        Instant confirmationTimestamp;
        String notes;
        Instant createdAt;
        Instant updatedAt;
    }

    @Data
    @Builder
    public static class UnfulfilledResponse {
        String requestId;
        String requirementId;
        int requiredQuantity;
        int fulfilledQuantity;
        int unfulfilledQuantity;
        String category;
        String itemName;
        String status;
        String lastActivity;
    }

    @Data
    @Builder
    public static class OverdueResponse {
        String requestId;
        String requirementId;
        int unfulfilledQuantity;
        String category;
        Instant createdDateTime;
        Instant lastActivity;
    }
}
