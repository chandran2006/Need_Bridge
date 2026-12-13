package com.needbridge.backend.service;

import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PriorityAssessmentServiceTest {

    private final PriorityAssessmentService service = new PriorityAssessmentService();

    @Test
    void medicalRequestGetsHighPriority() {
        Request request = new Request();
        request.setCategory("Medical");
        request.setDescription("Elderly person needs insulin urgently");
        request.setCreatedAt(Instant.now().minusSeconds(3600));
        Requirement r = new Requirement();
        r.setRequiredQuantity(10);
        request.setRequirements(List.of(r));

        var result = service.assess(request);

        assertTrue(result.score() >= 60);
        assertTrue(result.level() == Request.Priority.HIGH || result.level() == Request.Priority.CRITICAL);
        assertNotNull(result.explanation());
    }

    @Test
    void lowUrgencyRequestGetsLowOrMediumPriority() {
        Request request = new Request();
        request.setCategory("Other");
        request.setDescription("Need some books");
        request.setCreatedAt(Instant.now());
        Requirement r = new Requirement();
        r.setRequiredQuantity(1);
        request.setRequirements(List.of(r));

        var result = service.assess(request);

        assertTrue(result.score() >= 0 && result.score() <= 100);
        assertTrue(result.level() == Request.Priority.LOW || result.level() == Request.Priority.MEDIUM);
    }

    @Test
    void scoreIsAlwaysBetweenZeroAndHundred() {
        Request request = new Request();
        request.setCategory("Medical");
        request.setDescription("medical child elderly pregnant injured");
        request.setCreatedAt(Instant.now().minusSeconds(86400));
        Requirement r = new Requirement();
        r.setRequiredQuantity(500);
        request.setRequirements(List.of(r));

        var result = service.assess(request);

        assertTrue(result.score() >= 0 && result.score() <= 100);
    }
}
