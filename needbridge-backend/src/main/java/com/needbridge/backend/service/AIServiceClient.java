package com.needbridge.backend.service;

import com.needbridge.backend.dto.RequestDtos.CreateRequestRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.Map;

@Service
public class AIServiceClient {

    @Value("${ai.service.url:http://localhost:8000}")
    private String aiServiceUrl;

    private final RestTemplate restTemplate;

    public AIServiceClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restTemplate = new RestTemplate(factory);
    }

    public AiExtractionResult extractFromRequest(CreateRequestRequest request) {
        try {
            Map<String, Object> body = Map.of(
                    "title", request.getTitle() != null ? request.getTitle() : "",
                    "description", request.getDescription() != null ? request.getDescription() : "",
                    "category", request.getCategory() != null ? request.getCategory() : ""
            );
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    aiServiceUrl + "/ai/extract",
                    body,
                    Map.class
            );
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Object confidence = response.getBody().get("confidence");
                Object explanation = response.getBody().get("explanation");
                return new AiExtractionResult(
                        confidence != null ? confidence.toString() : null,
                        explanation != null ? explanation.toString() : null
                );
            }
        } catch (Exception e) {
            // AI service unavailable - caller falls back to manual processing
        }
        return null;
    }

    public record AiExtractionResult(String confidence, String explanation) {}
}
