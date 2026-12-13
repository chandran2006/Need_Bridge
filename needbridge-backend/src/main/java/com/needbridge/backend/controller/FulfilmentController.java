package com.needbridge.backend.controller;

import com.needbridge.backend.dto.FulfilmentDtos.*;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.FulfilmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/fulfilments")
@RequiredArgsConstructor
public class FulfilmentController {

    private final FulfilmentService fulfilmentService;
    private final UserRepository userRepository;
    private final JwtService jwtService;

    @GetMapping
    public ResponseEntity<?> getFulfilments(Authentication authentication,
                                              @RequestParam String requestId,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        Page<FulfilmentResponse> fulfilments = fulfilmentService.getByRequestId(requestId, page, size);
        return ResponseEntity.ok(Map.of(
                "content", fulfilments.getContent(),
                "page", fulfilments.getNumber(),
                "size", fulfilments.getSize(),
                "total_elements", fulfilments.getTotalElements(),
                "total_pages", fulfilments.getTotalPages()
        ));
    }

    @GetMapping("/unfulfilled")
    public ResponseEntity<?> getUnfulfilledFulfilments(Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        List<FulfilmentResponse> unfulfilled = fulfilmentService.getUnfulfilledFulfilments();
        return ResponseEntity.ok(Map.of("content", unfulfilled));
    }

    @GetMapping("/overdue")
    public ResponseEntity<?> getOverdueFulfilments(Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        List<OverdueResponse> overdue = fulfilmentService.getOverdueFulfilments();
        return ResponseEntity.ok(Map.of("content", overdue));
    }

    @PostMapping("/{id}/confirm")
    public ResponseEntity<?> confirmDelivery(@PathVariable String id,
                                               @Valid @RequestBody ConfirmFulfilmentRequest request,
                                               Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));
        if (!user.getRoles().contains(Role.VOLUNTEER) &&
                !user.getRoles().contains(Role.RESOURCE_PROVIDER) &&
                !user.getRoles().contains(Role.ADMIN) &&
                !user.getRoles().contains(Role.REQUESTER)) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized"));
        }

        try {
            var fulfilment = fulfilmentService.confirmDelivery(authentication, id, request);
            return ResponseEntity.ok(fulfilment);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getFulfilmentById(@PathVariable String id) {
        return ResponseEntity.notFound().build();
    }
}
