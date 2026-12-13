package com.needbridge.backend.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Document(collection = "notifications")
public class Notification {

    @Id
    private String id;

    @Indexed
    private String userId;

    @Indexed
    private NotificationType type;

    private String title;
    private String message;

    private String referenceId;
    private String referenceType;

    private boolean read;
    private Instant readAt;

    @CreatedDate
    private Instant createdAt;

    public enum NotificationType {
        REQUEST_CREATED, REQUEST_VERIFIED, PRIORITY_CHANGED, RESOURCE_MATCHED,
        ALLOCATION_ACCEPTED, ALLOCATION_REJECTED, DELIVERY_DISPATCHED, DELIVERY_COMPLETED,
        NEED_UNFULFILLED, EMERGENCY_ESCALATION, NEW_NOTIFICATION, VERIFICATION_REQUESTED
    }
}
