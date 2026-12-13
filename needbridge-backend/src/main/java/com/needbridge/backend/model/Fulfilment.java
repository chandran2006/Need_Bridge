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
@Document(collection = "fulfilments")
public class Fulfilment {

    @Id
    private String id;

    @Indexed
    private String requestId;
    @Indexed
    private String requirementId;
    @Indexed
    private String allocationId;
    @Indexed
    private String providerId;

    private int deliveredQuantity;
    private String unit;

    private FulfilmentStatus status;
    private String proofUrl;

    private String confirmedBy;
    private Instant confirmationTimestamp;

    private String notes;
    private Instant createdAt;
    @LastModifiedDate
    private Instant updatedAt;

    public enum FulfilmentStatus { PENDING_DELIVERY, DELIVERED, CONFIRMED, DISPUTED }
}
