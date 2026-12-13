package com.needbridge.backend.controller;

import com.needbridge.backend.dto.MatchingDtos;
import com.needbridge.backend.service.DuplicateDetectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiController {

    private final DuplicateDetectionService duplicateDetectionService;

    @PostMapping("/check-duplicates")
    public ResponseEntity<?> checkDuplicates(@RequestBody Map<String, Object> body) {
        Object candidates = body.get("candidates");
        if (!(candidates instanceof List)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "candidates list is required"
            ));
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> candidateList = (List<Map<String, Object>>) candidates;
        List<MatchingDtos.CandidateDto> dtos = candidateList.stream()
                .map(m -> {
                    MatchingDtos.CandidateDto dto = new MatchingDtos.CandidateDto();
                    dto.setRequestId(asString(m.get("request_id")));
                    dto.setRequestText(asString(m.get("text")));
                    dto.setTitle(asString(m.get("title")));
                    dto.setDescription(asString(m.get("description")));
                    dto.setCategory(asString(m.get("category")));
                    dto.setLocation(asString(m.get("location")));
                    return dto;
                })
                .toList();

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("request_text", body.get("request_text"));
        request.put("category", body.get("category"));
        request.put("location", body.get("location"));
        request.put("context", body.get("context"));
        request.put("candidates", dtos);

        var result = duplicateDetectionService.detectDuplicates(request);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("candidates", result.getCandidates());
        response.put("explanation", result.getExplanation());
        response.put("threshold", result.getThreshold());
        response.put("model_used", result.getModelUsed());
        response.put("semantic_model_loaded", result.isSemanticModelLoaded());
        response.put("fallback_used", result.isFallbackUsed());
        return ResponseEntity.ok(response);
    }

    private static String asString(Object value) {
        return value instanceof String s ? s : null;
    }
}
