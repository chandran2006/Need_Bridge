package com.needbridge.backend.controller;

import com.needbridge.backend.dto.MatchingDtos.*;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.ResourceMatchingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/allocations")
@RequiredArgsConstructor
public class AllocationController {

    private final ResourceMatchingService matchingService;
    private final UserRepository userRepository;
    private final JwtService jwtService;

    @GetMapping("/{id}")
    public ResponseEntity<?> getAllocation(@PathVariable String id) {
        var allocation = matchingService.getAllocation(id);
        if (allocation == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(allocation);
    }

    @PatchMapping("/{id}/accept")
    public ResponseEntity<?> acceptAllocation(@PathVariable String id,
                                               @RequestBody(required = false) Map<String, String> body,
                                               Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String volunteerId = null;
        if (body != null && body.containsKey("volunteerId")) {
            volunteerId = body.get("volunteerId");
        }

        try {
            var allocation = matchingService.acceptAllocation(id, volunteerId);
            return ResponseEntity.ok(allocation);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{id}/reject")
    public ResponseEntity<?> rejectAllocation(@PathVariable String id,
                                               @RequestBody AllocationRejectRequest request,
                                               Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));
        if (!user.getRoles().contains(Role.RESOURCE_PROVIDER) && !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized"));
        }

        try {
            var allocation = matchingService.rejectAllocation(id, request.getRejectionReason());
            return ResponseEntity.ok(allocation);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{id}/dispatch")
    public ResponseEntity<?> dispatchAllocation(@PathVariable String id, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));
        if (!user.getRoles().contains(Role.VOLUNTEER) && !user.getRoles().contains(Role.RESOURCE_PROVIDER) && !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized"));
        }

        try {
            var allocation = matchingService.dispatchAllocation(id);
            return ResponseEntity.ok(allocation);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{id}/complete")
    public ResponseEntity<?> completeAllocation(@PathVariable String id, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        boolean hasDeliveryRole = user.getRoles().contains(Role.VOLUNTEER) || user.getRoles().contains(Role.ADMIN);
        if (!hasDeliveryRole) {
            // A provider may complete only its own allocation.
            var existing = matchingService.getAllocation(id);
            boolean ownsAllocation = existing != null && user.getId().equals(existing.getProviderId());
            if (!ownsAllocation) {
                return ResponseEntity.status(403).body(Map.of("error", "Not authorized"));
            }
        }

        try {
            var allocation = matchingService.completeAllocation(id);
            return ResponseEntity.ok(allocation);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
