package com.needbridge.backend.dto;

import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.model.Request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

public class RequestDtos {

    @Data
    public static class CreateRequestRequest {
        @NotBlank
        String title;
        String description;
        @NotNull
        List<RequirementDto> requirements;
        String incidentId;
        String locationDescription;
        Double longitude;
        Double latitude;
        @NotBlank
        String category;
        String contactPhone;
        String source;
        String notes;
    }

    @Data
    public static class RequirementDto {
        String id;
        @NotBlank
        String category;
        String itemName;
        @Positive
        int requiredQuantity;
        @NotBlank
        String unit;
        String location;
        String notes;
    }

    @Data
    @Builder
    public static class RequestResponse {
        String id;
        String requesterId;
        String title;
        String description;
        List<Requirement> requirements;
        String category;
        String locationDescription;
        Double longitude;
        Double latitude;
        Request.Priority priority;
        double priorityScore;
        String priorityExplanation;
        String aiConfidence;
        String aiExplanation;
        Request.RequestStatus status;
        String verificationStatus;
        Instant createdAt;
        Instant updatedAt;
        boolean duplicateSuspected;
        String duplicateReason;
        List<String> duplicateCandidates;
    }

    @Data
    public static class UpdateRequestRequest {
        String title;
        String description;
        List<RequirementDto> requirements;
        String locationDescription;
        Double longitude;
        Double latitude;
    }

    @Data
    public static class StatusUpdateRequest {
        String status;
    }

    @Data
    public static class ApiError {
        int status;
        String error;
        String message;
        String path;
        Instant timestamp;
    }

    @Data
    @Builder
    public static class PaginatedResponse<T> {
        List<T> content;
        int page;
        int size;
        long totalElements;
        int totalPages;
        boolean first;
        boolean last;
    }
}
