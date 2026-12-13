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

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Document(collection = "resources")
public class Resource {

    @Id
    private String id;

    @Indexed
    private String providerId;

    @Indexed
    private String category;

    private String itemName;

    private int totalQuantity;
    private int availableQuantity;
    private int reservedQuantity;
    private int dispatchedQuantity;
    private int verifiedDeliveredQuantity;

    private String unit;

    private Instant expiryDate;

    private String locationDescription;
    @GeoSpatialIndexed(type = GeoSpatialIndexType.GEO_2DSPHERE)
    private GeoJsonPoint location;

    private ResourceAvailability status;

    private boolean verified;

    private String verificationStatus;

    @CreatedDate
    private Instant createdAt;
    @LastModifiedDate
    private Instant updatedAt;

    public enum ResourceAvailability { AVAILABLE, RESERVED, DISPATCHED, OUT_OF_STOCK, DEACTIVATED }
}
