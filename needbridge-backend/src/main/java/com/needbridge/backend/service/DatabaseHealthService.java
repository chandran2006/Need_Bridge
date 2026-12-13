package com.needbridge.backend.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

/**
 * Safe MongoDB diagnostic. It reports the database name and the ping result.
 * It never logs the connection string, username or password.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DatabaseHealthService {

    private final MongoTemplate mongoTemplate;

    public record PingResult(boolean ok, String database, String message) {}

    public PingResult ping() {
        String database = databaseName();
        try {
            Document result = mongoTemplate.getDb().runCommand(new Document("ping", 1));
            boolean ok = result != null && result.get("ok") != null;
            return new PingResult(ok, database,
                    ok ? "MongoDB ping succeeded" : "MongoDB ping returned no ok field");
        } catch (Exception e) {
            log.warn("MongoDB ping failed for database '{}': {}", database, e.getMessage());
            return new PingResult(false, database, "MongoDB ping failed: " + e.getMessage());
        }
    }

    private String databaseName() {
        try {
            return mongoTemplate.getDb().getName();
        } catch (Exception e) {
            return "unknown";
        }
    }
}
