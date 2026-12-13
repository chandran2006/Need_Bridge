package com.needbridge.backend.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class DatabaseStartupCheck {

    private final DatabaseHealthService databaseHealthService;
    private final MongoIndexInitializer mongoIndexInitializer;

    @EventListener(ApplicationReadyEvent.class)
    public void checkDatabase() {
        var result = databaseHealthService.ping();
        if (result.ok()) {
            log.info("MongoDB ping OK (database={})", result.database());
            mongoIndexInitializer.createIndexes();
        } else {
            log.error("MongoDB ping FAILED (database={}): {}", result.database(), result.message());
        }
    }
}
