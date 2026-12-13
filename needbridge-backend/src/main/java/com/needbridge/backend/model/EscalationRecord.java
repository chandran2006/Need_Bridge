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
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Document(collection = "escalation_records")
public class EscalationRecord {

    @Id
    private String id;

    @Indexed
    private String requestId;
    @Indexed
    private String escalatorUserId;

    private String escalateReason;
    private EscalationLevel level;

    private List<String> notifiedUserIds;

    private EscalationStatus status;

    private Instant expiresAt;

    private String resolutionNotes;
    private String resolvedBy;
    private Instant resolvedAt;

    @CreatedDate
    private Instant createdAt;
    @LastModifiedDate
    private Instant updatedAt;

    public enum EscalationLevel { LEVEL_1, LEVEL_2, LEVEL_3 }
    public enum EscalationStatus { OPEN, RESOLVED, EXPIRED }
}
