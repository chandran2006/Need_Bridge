package com.needbridge.backend.service;

import com.needbridge.backend.model.Request;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
public class PriorityAssessmentService {

    // Prototype weights (not validated emergency triage standards)
    private static final double MEDICAL_WEIGHT = 0.35;
    private static final double VULNERABILITY_WEIGHT = 0.20;
    private static final double AFFECTED_WEIGHT = 0.15;
    private static final double WAITING_WEIGHT = 0.15;
    private static final double RESOURCE_SCARCITY_WEIGHT = 0.15;

    public record PriorityResult(Request.Priority level, double score, String explanation) {}

    public PriorityResult assess(Request request) {
        double medical = extractMedicalUrgency(request);
        double vulnerability = extractVulnerabilityFactor(request);
        double affected = extractAffectedPeopleFactor(request);
        double waiting = extractWaitingFactor(request);
        double scarcity = extractResourceScarcityFactor(request);

        double score = MEDICAL_WEIGHT * medical +
                VULNERABILITY_WEIGHT * vulnerability +
                AFFECTED_WEIGHT * affected +
                WAITING_WEIGHT * waiting +
                RESOURCE_SCARCITY_WEIGHT * scarcity;

        score = Math.max(0, Math.min(100, score));

        Request.Priority level = score >= 80 ? Request.Priority.CRITICAL :
                score >= 60 ? Request.Priority.HIGH :
                score >= 35 ? Request.Priority.MEDIUM : Request.Priority.LOW;

        List<String> factors = new ArrayList<>();
        factors.add(String.format("Medical urgency: %.0f/100", medical));
        factors.add(String.format("Vulnerability factor: %.0f/100", vulnerability));
        factors.add(String.format("Affected people factor: %.0f/100", affected));
        factors.add(String.format("Waiting time factor: %.0f/100", waiting));
        factors.add(String.format("Resource scarcity factor: %.0f/100", scarcity));

        String explanation = "Priority score calculated using weighted factors: " +
                "Medical(35%)=" + String.format("%.0f", medical) + ", " +
                "Vulnerability(20%)=" + String.format("%.0f", vulnerability) + ", " +
                "Affected(15%)=" + String.format("%.0f", affected) + ", " +
                "Waiting(15%)=" + String.format("%.0f", waiting) + ", " +
                "Scarcity(15%)=" + String.format("%.0f", scarcity) + ". " +
                "Total score: " + String.format("%.1f", score) + " → " + level;

        return new PriorityResult(level, score, explanation);
    }

    private double extractMedicalUrgency(Request request) {
        String description = (request.getDescription() != null ? request.getDescription().toLowerCase() : "");
        String category = (request.getCategory() != null ? request.getCategory().toLowerCase() : "");

        if (description.contains("medical") || description.contains("medicine") ||
                description.contains("hospital") || description.contains("doctor") ||
                description.contains("injured") || description.contains("sick") ||
                description.contains("chronic") || description.contains("diabetes") ||
                description.contains("oxygen") || description.contains("insulin") ||
                category.contains("medicine") || category.contains("medical")) {
            return 90;
        }
        return 30;
    }

    private double extractVulnerabilityFactor(Request request) {
        String description = (request.getDescription() != null ? request.getDescription().toLowerCase() : "");
        if (description.contains("child") || description.contains("children") ||
                description.contains("elderly") || description.contains("senior") ||
                description.contains("pregnant") || description.contains("disabled") ||
                description.contains("vulnerable") || description.contains("alone") ||
                description.contains("infant") || description.contains("baby")) {
            return 80;
        }
        return 40;
    }

    private double extractAffectedPeopleFactor(Request request) {
        if (request.getRequirements() != null && !request.getRequirements().isEmpty()) {
            int totalAffected = request.getRequirements().stream()
                    .mapToInt(r -> r.getRequiredQuantity())
                    .sum();
            if (totalAffected > 100) return 95;
            if (totalAffected > 50) return 80;
            if (totalAffected > 20) return 60;
            if (totalAffected > 5) return 40;
            return 20;
        }
        return 30;
    }

    private double extractWaitingFactor(Request request) {
        if (request.getCreatedAt() == null) return 0;
        Duration waiting = Duration.between(request.getCreatedAt(), Instant.now());
        long minutes = waiting.toMinutes();
        if (minutes <= 0) return 0;
        if (minutes < 30) return 30;
        if (minutes < 60) return 50;
        if (minutes < 120) return 70;
        if (minutes < 240) return 85;
        return 95;
    }

    private double extractResourceScarcityFactor(Request request) {
        // Could query resource availability; using baseline
        String category = (request.getCategory() != null ? request.getCategory().toLowerCase() : "");
        if (category.contains("medicine") || category.contains("medical")) return 70;
        if (category.contains("water") || category.contains("food")) return 50;
        return 30;
    }
}
