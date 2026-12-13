package com.needbridge.backend.service;

import com.needbridge.backend.dto.MatchingDtos.DuplicateCheckRequest;
import com.needbridge.backend.dto.MatchingDtos.DuplicateCheckResponse;
import com.needbridge.backend.dto.MatchingDtos.DuplicateCandidate;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.repository.RequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DuplicateDetectionService {

    private final RequestRepository requestRepository;

    public record DuplicateResult(
            boolean duplicateSuspected,
            String reason,
            List<String> candidateIds)
    {}

    /**
     * Duplicate check for a request that is still being created.
     * Returns candidate request ids only; nothing is merged or deleted.
     */
    public DuplicateResult detectDuplicates(Request request) {
        if (request == null) {
            return new DuplicateResult(false, null, List.of());
        }
        String text = buildText(request);
        String requesterId = request.getRequesterId();

        List<Request> recentRequests = requesterId == null || requesterId.isBlank()
                ? List.of()
                : requestRepository.findByRequesterIdAndStatusIn(
                        requesterId,
                        List.of(Request.RequestStatus.PENDING, Request.RequestStatus.ACTIVE,
                                Request.RequestStatus.IN_PROGRESS));

        List<String> candidateIds = new ArrayList<>();
        double highest = 0;
        for (Request existing : recentRequests) {
            if (existing.getId() == null || existing.getId().equals(request.getId())) continue;
            double similarity = computeSimilarity(text, existing,
                    request.getCategory(), request.getLocationDescription());
            if (similarity >= 0.5) {
                candidateIds.add(existing.getId());
                highest = Math.max(highest, similarity);
            }
        }

        if (candidateIds.isEmpty()) {
            return new DuplicateResult(false, null, List.of());
        }
        String reason = String.format(
                "%d similar request(s) found, highest similarity %.2f. Human review recommended.",
                candidateIds.size(), round(highest));
        return new DuplicateResult(true, reason, candidateIds);
    }

    public DuplicateCheckResponse detectDuplicates(Map<String, Object> payload) {
        String requestText = payload.get("request_text") instanceof String
                ? (String) payload.get("request_text")
                : "";
        String category = payload.get("category") instanceof String
                ? (String) payload.get("category")
                : null;
        String location = payload.get("location") instanceof String
                ? (String) payload.get("location")
                : null;

        @SuppressWarnings("unchecked")
        List<com.needbridge.backend.dto.MatchingDtos.CandidateDto> candidateDtos =
                payload.get("candidates") instanceof List<?> list
                        ? list.stream()
                                .map(item -> {
                                    Map<String, Object> m = (Map<String, Object>) item;
                                    com.needbridge.backend.dto.MatchingDtos.CandidateDto dto =
                                            new com.needbridge.backend.dto.MatchingDtos.CandidateDto();
                                    dto.setRequestId((String) m.get("request_id"));
                                    dto.setRequestText((String) m.get("text"));
                                    dto.setTitle((String) m.get("title"));
                                    dto.setDescription((String) m.get("description"));
                                    dto.setCategory((String) m.get("category"));
                                    dto.setLocation((String) m.get("location"));
                                    return dto;
                                })
                                .collect(Collectors.toList())
                        : List.of();

        List<Request> recentRequests = extractRequesterIdFromContext(payload) == null
                ? List.of()
                : requestRepository.findByRequesterIdAndStatusIn(
                extractRequesterIdFromContext(payload),
                List.of(Request.RequestStatus.PENDING, Request.RequestStatus.ACTIVE,
                        Request.RequestStatus.IN_PROGRESS));

        List<DuplicateCandidate> candidates = new ArrayList<>();
        double highestSimilarity = 0;

        for (Request existing : recentRequests) {
            if (existing.getId().equals(extractContextId(payload))) continue;

            double similarity = computeSimilarity(requestText, existing, category, location);
            if (similarity >= 0.5) {
                candidates.add(new DuplicateCandidate(
                        existing.getId(),
                        round(similarity),
                        String.format("Similarity %.2f with an existing request.", similarity),
                        "review",
                        confidenceLabel(similarity)));
                if (similarity > highestSimilarity) {
                    highestSimilarity = similarity;
                }
            }
        }

        boolean fallbackUsed = false;
        String modelUsed = "lexical-fallback";

        if (candidates.isEmpty() && !recentRequests.isEmpty()) {
            fallbackUsed = true;
        }

        String explanation = candidates.isEmpty()
                ? "No duplicate candidates reached the threshold."
                : String.format(
                        "Found %d potential duplicate candidate(s) with similarity >= 0.5. "
                                + "Review is recommended. Requests are not merged automatically.",
                        candidates.size());

        return new DuplicateCheckResponse(
                candidates,
                explanation,
                0.5,
                modelUsed,
                false,
                fallbackUsed);
    }

    private String extractRequesterIdFromContext(Map<String, Object> payload) {
        Object context = payload.get("context");
        if (context instanceof Map<?, ?> ctx) {
            Object requesterId = ctx.get("requester_id");
            if (requesterId instanceof String s && !s.isBlank()) {
                return s;
            }
        }
        return null;
    }

    private String extractContextId(Map<String, Object> payload) {
        Object context = payload.get("context");
        if (context instanceof Map<?, ?> ctx) {
            Object id = ctx.get("request_id");
            if (id instanceof String s && !s.isBlank()) {
                return s;
            }
        }
        return null;
    }

    private double computeSimilarity(String requestText, Request existing,
                                     String category, String location) {
        double textScore = computeTextSimilarity(requestText,
                buildText(existing));
        double categoryScore = category != null && category.equals(existing.getCategory()) ? 0.3 : 0;
        double locationScore = computeLocationSimilarity(requestText, location,
                existing);
        double requirementScore = computeRequirementSimilarity(requestText,
                existing);

        return Math.min(1.0, textScore * 0.4 + categoryScore + locationScore * 0.2
                + requirementScore * 0.3);
    }

    private double computeTextSimilarity(String text1, String text2) {
        if (text1 == null || text1.isBlank() || text2 == null || text2.isBlank()) {
            return 0.1;
        }
        Set<String> tokens1 = tokenize(text1);
        Set<String> tokens2 = tokenize(text2);
        if (tokens1.isEmpty() && tokens2.isEmpty()) return 0.1;
        Set<String> intersection = new HashSet<>(tokens1);
        intersection.retainAll(tokens2);
        Set<String> union = new HashSet<>(tokens1);
        union.addAll(tokens2);
        if (union.isEmpty()) return 0.1;
        return (double) intersection.size() / union.size();
    }

    private Set<String> tokenize(String text) {
        Set<String> tokens = new HashSet<>();
        for (String word : text.toLowerCase().replaceAll("[^a-z0-9 ]", " ").split("\\s+")) {
            if (word.length() > 2) tokens.add(word);
        }
        return tokens;
    }

    private String buildText(Request request) {
        StringBuilder sb = new StringBuilder();
        if (request.getTitle() != null) sb.append(request.getTitle()).append(" ");
        if (request.getDescription() != null) sb.append(request.getDescription()).append(" ");
        if (request.getLocationDescription() != null) sb.append(request.getLocationDescription()).append(" ");
        if (request.getRequirements() != null) {
            for (Requirement req : request.getRequirements()) {
                if (req.getItemName() != null) sb.append(req.getItemName()).append(" ");
                if (req.getNotes() != null) sb.append(req.getNotes()).append(" ");
            }
        }
        return sb.toString().trim();
    }

    private double computeLocationSimilarity(String requestText, String requestLocation,
                                             Request existing) {
        if (requestLocation != null && existing.getLocationDescription() != null) {
            return requestLocation.equalsIgnoreCase(existing.getLocationDescription()) ? 0.3 : 0.05;
        }
        if (existing.getLocation() != null) {
            return 0.05;
        }
        return 0.05;
    }

    private double computeRequirementSimilarity(String requestText, Request existing) {
        if (existing.getRequirements() == null) return 0.1;
        Set<String> cats2 = existing.getRequirements().stream()
                .map(r -> (r.getCategory() != null ? r.getCategory() : "") + ":"
                        + (r.getItemName() != null ? r.getItemName() : ""))
                .collect(Collectors.toSet());
        if (cats2.isEmpty()) return 0.2;
        Set<String> tokens1 = tokenize(requestText);
        Set<String> intersection = new HashSet<>(tokens1);
        intersection.retainAll(cats2);
        Set<String> union = new HashSet<>(tokens1);
        union.addAll(cats2);
        if (union.isEmpty()) return 0.2;
        return (double) intersection.size() / union.size();
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private String confidenceLabel(double value) {
        if (value >= 0.8) return "high";
        if (value >= 0.65) return "medium";
        return "low";
    }
}
