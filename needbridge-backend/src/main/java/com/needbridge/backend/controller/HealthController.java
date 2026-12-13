package com.needbridge.backend.controller;

import com.needbridge.backend.service.DatabaseHealthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/health")
@RequiredArgsConstructor
public class HealthController {

    private final DatabaseHealthService databaseHealthService;

    @GetMapping("/db")
    public ResponseEntity<?> database() {
        var result = databaseHealthService.ping();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", result.ok());
        body.put("database", result.database());
        body.put("message", result.message());
        return result.ok() ? ResponseEntity.ok(body) : ResponseEntity.status(503).body(body);
    }
}
