package com.needbridge.backend.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Document(collection = "allocations")
public class Allocation {

    @Id
    private String id;

    @Indexed
    private String requestId;
    @Indexed
    private String requirementId;
    @Indexed
    private String resourceId;
    @Indexed
    private String providerId;
    @Indexed
    private String volunteerId;

    private int quantity;
    private String unit;

    @Indexed
    private AllocationStatus status;

    private Instant acceptedAt;
    private Instant rejectedAt;
    private Instant dispatchedAt;
    private Instant completedAt;

    private String deliveryInstructions;
    private String pickupAddress;
    private String deliveryAddress;

    private String notes;
    private String rejectionReason;

    @CreatedDate
    private Instant createdAt;
    @LastModifiedDate
    private Instant updatedAt;

    public enum AllocationStatus { PENDING, ACCEPTED, REJECTED, DISPATCHED, COMPLETED, CANCELLED }
}
