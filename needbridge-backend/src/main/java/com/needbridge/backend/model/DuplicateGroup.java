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
@Document(collection = "duplicate_groups")
public class DuplicateGroup {

    @Id
    private String id;

    @Indexed
    private String primaryRequestId;
    private List<String> candidateRequestIds;

    private double similarityScore;
    private String similarityReason;
    private String aiContext;

    private DuplicateStatus status;
    private String reviewedBy;
    private Instant reviewedAt;
    private String reviewDecision;
    private String reviewNotes;

    @CreatedDate
    private Instant createdAt;
    @LastModifiedDate
    private Instant updatedAt;

    public enum DuplicateStatus { PENDING_REVIEW, CONFIRMED_DUPLICATE, NOT_DUPLICATE, FLAGGED }
}
