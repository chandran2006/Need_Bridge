package com.needbridge.backend.controller;

import com.needbridge.backend.model.Incident;
import com.needbridge.backend.service.IncidentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/incidents")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentService incidentService;

    @PostMapping
    public ResponseEntity<?> createIncident(@RequestBody Map<String, Object> body) {
        String title = (String) body.get("title");
        String description = (String) body.get("description");
        String type = (String) body.get("type");
        Double longitude = (Double) body.get("longitude");
        Double latitude = (Double) body.get("latitude");

        if (title == null || type == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "title and type required"));
        }

        Incident incident = incidentService.createIncident(
                title,
                description != null ? description : "",
                type,
                longitude != null ? longitude : 0.0,
                latitude != null ? latitude : 0.0,
                null
        );

        return ResponseEntity.ok(Map.of(
                "id", incident.getId(),
                "code", incident.getCode(),
                "title", incident.getTitle(),
                "type", incident.getType(),
                "status", incident.getStatus()
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getIncident(@PathVariable String id) {
        return incidentService.findById(id)
                .map(incident -> ResponseEntity.ok(Map.of(
                        "id", incident.getId(),
                        "code", incident.getCode(),
                        "title", incident.getTitle(),
                        "description", incident.getDescription(),
                        "type", incident.getType(),
                        "status", incident.getStatus(),
                        "location", incident.getLocation() != null ?
                                Map.of("longitude", incident.getLocation().getX(), "latitude", incident.getLocation().getY()) : null
                )))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<?> getAllIncidents() {
        return ResponseEntity.ok(incidentService.findAll().stream().map(incident ->
                Map.of(
                        "id", incident.getId(),
                        "code", incident.getCode(),
                        "title", incident.getTitle(),
                        "type", incident.getType(),
                        "status", incident.getStatus()
                )
        ).toList());
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<?> updateStatus(@PathVariable String id, @RequestBody Map<String, String> body) {
        String status = body.get("status");
        if (status == null) return ResponseEntity.badRequest().body(Map.of("error", "status required"));

        try {
            Incident incident = incidentService.updateStatus(id, status);
            return ResponseEntity.ok(Map.of("id", incident.getId(), "status", incident.getStatus()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
