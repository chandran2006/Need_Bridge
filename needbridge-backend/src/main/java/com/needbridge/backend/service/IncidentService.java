package com.needbridge.backend.service;

import com.needbridge.backend.model.Incident;
import com.needbridge.backend.repository.IncidentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class IncidentService {

    private final IncidentRepository incidentRepository;

    public Incident createIncident(String title, String description, String type,
                                   double longitude, double latitude,
                                   String status) {
        Incident incident = new Incident();
        incident.setTitle(title);
        incident.setDescription(description);
        incident.setType(type);
        incident.setLocation(new org.springframework.data.mongodb.core.geo.GeoJsonPoint(longitude, latitude));
        incident.setStatus(status != null ? status : "ACTIVE");
        incident.setCreatedAt(Instant.now());
        incident.setUpdatedAt(Instant.now());
        incident.setCode("INC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());

        return incidentRepository.save(incident);
    }

    public Optional<Incident> findById(String id) {
        return incidentRepository.findById(id);
    }

    public List<Incident> findAll() {
        return incidentRepository.findAll();
    }

    public List<Incident> findByStatus(String status) {
        return incidentRepository.findByStatus(status);
    }

    public Incident updateStatus(String id, String status) {
        Incident incident = incidentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Incident not found"));
        incident.setStatus(status);
        incident.setUpdatedAt(Instant.now());
        return incidentRepository.save(incident);
    }
}
