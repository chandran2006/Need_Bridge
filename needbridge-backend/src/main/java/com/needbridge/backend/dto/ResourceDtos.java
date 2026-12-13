package com.needbridge.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

public class ResourceDtos {

    @Data
    public static class CreateResourceRequest {
        @NotBlank
        String category;
        @NotBlank
        String itemName;
        @Positive
        int totalQuantity;
        @NotBlank
        String unit;
        Instant expiryDate;
        String locationDescription;
        Double longitude;
        Double latitude;
    }

    @Data
    @Builder
    public static class ResourceResponse {
        String id;
        String providerId;
        String category;
        String itemName;
        int totalQuantity;
        int availableQuantity;
        int reservedQuantity;
        int dispatchedQuantity;
        int verifiedDeliveredQuantity;
        String unit;
        Instant expiryDate;
        String locationDescription;
        Double longitude;
        Double latitude;
        String status;
        boolean verified;
        String verificationStatus;
        Instant createdAt;
    }

    @Data
    public static class UpdateResourceRequest {
        String itemName;
        int totalQuantity;
        Instant expiryDate;
        String locationDescription;
        Double longitude;
        Double latitude;
    }

    @Data
    public static class AvailabilityUpdateRequest {
        String status;
    }

    @Data
    @Builder
    public static class NearbyResourceResponse {
        ResourceResponse resource;
        double distanceMeters;
    }
}
