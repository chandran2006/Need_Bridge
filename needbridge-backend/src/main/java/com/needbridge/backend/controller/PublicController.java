package com.needbridge.backend.controller;

import com.needbridge.backend.model.Fulfilment;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.repository.FulfilmentRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.ResourceRepository;
import com.needbridge.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Public, read-only endpoints used by the landing page.
 * Exposes aggregate counts only. No personal data leaves this controller.
 */
@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
public class PublicController {

    private final RequestRepository requestRepository;
    private final ResourceRepository resourceRepository;
    private final FulfilmentRepository fulfilmentRepository;
    private final UserRepository userRepository;

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("totalRequests", requestRepository.count());
        body.put("fulfilledRequests", requestRepository.countByStatus(Request.RequestStatus.FULFILLED));
        body.put("totalResources", resourceRepository.count());
        body.put("verifiedDeliveries", fulfilmentRepository.countByStatusIn(
                java.util.List.of(Fulfilment.FulfilmentStatus.DELIVERED, Fulfilment.FulfilmentStatus.CONFIRMED)));
        body.put("volunteers", userRepository.countByRolesContaining(Role.VOLUNTEER));
        body.put("providers", userRepository.countByRolesContaining(Role.RESOURCE_PROVIDER));
        return ResponseEntity.ok(body);
    }
}
