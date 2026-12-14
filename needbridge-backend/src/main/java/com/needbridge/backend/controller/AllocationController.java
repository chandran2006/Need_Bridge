package com.needbridge.backend.controller;

import com.needbridge.backend.dto.MatchingDtos.*;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.RequestRepository;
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
    private final RequestRepository requestRepository;
    private final JwtService jwtService;

    /**
     * One allocation. Only the parties of this allocation may read it:
     * an admin, the provider, the assigned volunteer, or the request owner.
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getAllocation(@PathVariable String id, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        var allocation = matchingService.getAllocation(id);
        if (allocation == null) return ResponseEntity.notFound().build();

        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        boolean allowed = user.getRoles().contains(Role.ADMIN)
                || user.getId().equals(allocation.getProviderId())
                || user.getId().equals(allocation.getVolunteerId())
                || requestOwnerMatches(allocation.getRequestId(), user.getId());
        if (!allowed) return ResponseEntity.status(403).body(Map.of("error", "Not authorized"));
        return ResponseEntity.ok(allocation);
    }

    private boolean requestOwnerMatches(String requestId, String userId) {
        if (requestId == null || userId == null) return false;
        return requestRepository.findById(requestId)
                .map(request -> userId.equals(request.getRequesterId()))
                .orElse(false);
    }

    @PatchMapping("/{id}/accept")
    public ResponseEntity<?> acceptAllocation(@PathVariable String id,
                                               @RequestBody(required = false) Map<String, String> body,
                                               Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        boolean isAdmin = user.getRoles().contains(Role.ADMIN);
        if (!isAdmin && !user.getRoles().contains(Role.VOLUNTEER)) {
            return ResponseEntity.status(403).body(Map.of("error", "Only a volunteer can accept a delivery"));
        }

        // A volunteer always accepts for themselves. Only an admin may assign
        // the delivery to a different volunteer id.
        String volunteerId = user.getId();
        if (isAdmin && body != null && body.get("volunteerId") != null 
                && !body.get("volunteerId").isBlank()) {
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
