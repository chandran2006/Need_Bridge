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
import java.util.ArrayList;
import java.util.List;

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
    private Instant pickedUpAt;
    private Instant inTransitAt;
    private Instant dispatchedAt;
    private Instant completedAt;

    /** Delivery proof. The file name and type stay internal to the server. */
    private String proofFileName;
    private String proofContentType;
    private String problemReport;

    /** Every status change, oldest first. This is the delivery status history. */
    @Builder.Default
    private List<StatusEvent> statusHistory = new ArrayList<>();

    private String deliveryInstructions;
    private String pickupAddress;
    private String deliveryAddress;

    private String notes;
    private String rejectionReason;

    @CreatedDate
    private Instant createdAt;
    @LastModifiedDate
    private Instant updatedAt;

    public enum AllocationStatus {
        PENDING, ACCEPTED, PICKED_UP, IN_TRANSIT, DISPATCHED, COMPLETED, REJECTED, CANCELLED
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StatusEvent {
        private String status;
        private Instant at;
        private String by;
    }
}
