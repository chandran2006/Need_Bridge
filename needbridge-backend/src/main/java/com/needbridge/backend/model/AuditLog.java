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
@Document(collection = "audit_logs")
public class AuditLog {

    @Id
    private String id;

    @Indexed
    private String userId;

    private String username;
    private String action;
    private String resourceType;
    private String resourceId;
    private String details;

    private AuditOutcome outcome;
    private String explanation;

    @CreatedDate
    private Instant createdAt;

    public enum AuditOutcome { SUCCESS, FAILURE, REJECTED, BLOCKED }
}
