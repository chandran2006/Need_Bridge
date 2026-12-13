package com.needbridge.backend.service;

import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.repository.RequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DuplicateDetectionServiceTest {

    @Mock RequestRepository requestRepository;
    @InjectMocks DuplicateDetectionService service;

    @Test
    void similarRequestIsFlaggedButNotMerged() {
        Request existing = new Request();
        existing.setId("old-1");
        existing.setRequesterId("user-1");
        existing.setTitle("Food for family");
        existing.setDescription("Need food for children");
        existing.setCategory("Food");
        existing.setLocationDescription("Chennai");
        Requirement r = new Requirement();
        r.setCategory("Food");
        r.setItemName("Rice");
        existing.setRequirements(List.of(r));

        when(requestRepository.findByRequesterIdAndStatusIn(eq("user-1"), anyList()))
                .thenReturn(List.of(existing));

        Request newRequest = new Request();
        newRequest.setRequesterId("user-1");
        newRequest.setTitle("Food for family");
        newRequest.setDescription("Need food for children");
        newRequest.setCategory("Food");
        newRequest.setLocationDescription("Chennai");
        newRequest.setRequirements(List.of(r));

        Map<String, Object> context = new java.util.HashMap<>();
        context.put("requester_id", newRequest.getRequesterId());
        context.put("request_id", newRequest.getId());
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("request_text", newRequest.getTitle() + " " + newRequest.getDescription());
        payload.put("category", newRequest.getCategory());
        payload.put("location", newRequest.getLocationDescription());
        payload.put("context", context);
        var result = service.detectDuplicates(payload);

        assertTrue(result.getCandidates().size() > 0);
        assertTrue(result.getCandidates().stream().anyMatch(c -> "old-1".equals(c.getRequestId())));
        verify(requestRepository, never()).delete(any());
        verify(requestRepository, never()).deleteById(anyString());
        verify(requestRepository, never()).save(any());
    }
}
