package com.needbridge.backend.service;

import com.needbridge.backend.model.Incident;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Resource;
import com.needbridge.backend.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeospatialIndex;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Component;

/**
 * Creates the indexes the application needs, including the 2dsphere location
 * indexes. It runs after the server is ready, so a database outage is reported
 * but does not stop the application from starting.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MongoIndexInitializer {

    private final MongoTemplate mongoTemplate;

    public void createIndexes() {
        IndexOperations requests = mongoTemplate.indexOps(Request.class);
        ensure(requests, new Index().on("requesterId", Sort.Direction.ASC));
        ensure(requests, new Index().on("category", Sort.Direction.ASC));
        ensure(requests, new Index().on("priority", Sort.Direction.ASC));
        ensure(requests, new Index().on("status", Sort.Direction.ASC));
        ensure(requests, new Index().on("createdAt", Sort.Direction.DESC));
        ensure(requests, new GeospatialIndex("location").typed(GeoSpatialIndexType.GEO_2DSPHERE));

        IndexOperations resources = mongoTemplate.indexOps(Resource.class);
        ensure(resources, new Index().on("providerId", Sort.Direction.ASC));
        ensure(resources, new Index().on("category", Sort.Direction.ASC));
        ensure(resources, new GeospatialIndex("location").typed(GeoSpatialIndexType.GEO_2DSPHERE));

        IndexOperations incidents = mongoTemplate.indexOps(Incident.class);
        ensure(incidents, new GeospatialIndex("location").typed(GeoSpatialIndexType.GEO_2DSPHERE));

        IndexOperations users = mongoTemplate.indexOps(User.class);
        ensure(users, new Index().on("username", Sort.Direction.ASC).unique());
        ensure(users, new Index().on("email", Sort.Direction.ASC).unique());

        log.info("MongoDB index check finished (2dsphere location indexes included)");
    }

    private void ensure(IndexOperations ops, IndexDefinition index) {
        try {
            ops.ensureIndex(index);
        } catch (Exception e) {
            log.warn("Could not create index {}: {}", index.getIndexKeys(), e.getMessage());
        }
    }
}
