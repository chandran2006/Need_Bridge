package com.needbridge.backend.integration;

import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.model.Resource;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.ResourceRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeospatialIndex;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MongoDB-backed tests. They need a reachable MongoDB. Set TEST_MONGO_URI to an
 * isolated test database, for example:
 *   TEST_MONGO_URI=mongodb://localhost:27017/needbridge_test
 * They are excluded from the default `mvn test` run by the `integration` tag.
 */
@Tag("integration")
@DataMongoTest
class MongoIntegrationTest {

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        String uri = System.getenv().getOrDefault("TEST_MONGO_URI",
                "mongodb://localhost:27017/needbridge_test");
        registry.add("spring.data.mongodb.uri", () -> uri);
    }

    @Autowired MongoTemplate mongoTemplate;
    @Autowired RequestRepository requestRepository;
    @Autowired ResourceRepository resourceRepository;

    @Test
    void pingSucceeds() {
        var result = mongoTemplate.getDb().runCommand(new org.bson.Document("ping", 1));
        assertNotNull(result);
        assertEquals(1.0, result.get("ok"));
    }

    @Test
    void requestRoundTripPreservesRequirementId() {
        Request request = new Request();
        request.setRequesterId("test-user");
        request.setTitle("Test request");
        request.setCategory("Food");
        request.setStatus(Request.RequestStatus.PENDING);
        request.setCreatedAt(Instant.now());
        Requirement r = new Requirement();
        r.setId("item-1");
        r.setCategory("Food");
        r.setRequiredQuantity(10);
        r.setUnit("kg");
        request.setRequirements(List.of(r));

        Request saved = requestRepository.save(request);
        Request loaded = requestRepository.findById(saved.getId()).orElseThrow();

        assertEquals("item-1", loaded.getRequirements().get(0).getId());
        requestRepository.deleteById(saved.getId());
    }

    @Test
    void resourceRoundTripAndAvailableQuery() {
        Resource resource = new Resource();
        resource.setProviderId("test-provider");
        resource.setCategory("Food");
        resource.setItemName("Rice");
        resource.setAvailableQuantity(5);
        resource.setUnit("kg");
        resource.setStatus(Resource.ResourceAvailability.AVAILABLE);
        resource.setVerified(true);

        Resource saved = resourceRepository.save(resource);
        var page = resourceRepository.findAvailableByCategory("Food", PageRequest.of(0, 10));

        assertTrue(page.getContent().stream().anyMatch(r -> r.getId().equals(saved.getId())));
        resourceRepository.deleteById(saved.getId());
    }

    @Test
    void geospatialIndexExists() {
        mongoTemplate.indexOps(Request.class)
                .ensureIndex(new GeospatialIndex("location").typed(GeoSpatialIndexType.GEO_2DSPHERE));
        List<IndexInfo> indexes = mongoTemplate.indexOps(Request.class).getIndexInfo();
        assertTrue(indexes.stream().anyMatch(i -> i.getIndexFields().stream()
                .anyMatch(f -> f.getKey().equals("location")
                        && f.getDirection().name().contains("2DSPHERE"))));
    }
}
