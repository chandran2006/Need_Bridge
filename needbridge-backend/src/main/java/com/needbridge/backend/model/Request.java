package com.needbridge.backend.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexed;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Document(collection = "requests")
public class Request {

    @Id
    private String id;

    @Indexed
    private String requesterId;

    private String incidentId;

    private String title;

    private String description;

    private List<Requirement> requirements;

    @Indexed
    private String category;

    private String locationDescription;

    @GeoSpatialIndexed(type = GeoSpatialIndexType.GEO_2DSPHERE)
    private GeoJsonPoint location;

    @Indexed
    private Priority priority;

    private double priorityScore;

    private String priorityExplanation;

    private String aiConfidence;

    private String aiExplanation;

    @Indexed
    private RequestStatus status;

    private String verificationStatus;

    /** Reason entered by an administrator when a request is rejected. */
    private String verificationReason;

    private boolean verified;

    @Indexed
    private Instant createdAt;

    private Instant updatedAt;

    private Instant expiresAt;

    private boolean duplicateSuspected;
    private String duplicateReason;
    private List<String> duplicateCandidates;

    private String source; // WEB, GUEST, MOBILE

    private String contactPhone;

    private String supportingDocument;

    private Instant lastEscalationAt;

    public enum Priority { CRITICAL, HIGH, MEDIUM, LOW }
    public enum RequestStatus { PENDING, ACTIVE, IN_PROGRESS, PARTIALLY_FULFILLED, FULFILLED, CANCELLED }
}
