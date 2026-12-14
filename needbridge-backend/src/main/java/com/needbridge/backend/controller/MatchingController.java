package com.needbridge.backend.controller;

import com.needbridge.backend.dto.MatchingDtos.*;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.model.Resource;
import com.needbridge.backend.repository.ResourceRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.ResourceMatchingService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/matching")
@RequiredArgsConstructor
public class MatchingController {

    private final ResourceMatchingService matchingService;
    private final UserRepository userRepository;
    private final ResourceRepository resourceRepository;
    private final JwtService jwtService;

    @PostMapping("/run/{requestId}")
    public ResponseEntity<?> runMatching(@PathVariable String requestId,
                                         @RequestBody Map<String, String> body,
                                         Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String requirementId = body.get("requirementId");
        if (requirementId == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "requirementId required"));
        }

        try {
            String effectiveRequirementId = matchingService.resolveRequirementId(requestId, requirementId);
            var result = matchingService.matchResources(requestId, effectiveRequirementId);
            return ResponseEntity.ok(Map.of(
                    "requirementId", result.getRequirementId(),
                    "candidates", result.getCandidates(),
                    "explanation", result.getExplanation()
            ));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/{requestId}/candidates")
    public ResponseEntity<?> getCandidates(@PathVariable String requestId,
                                            @RequestParam(required = false) String requirementId,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        try {
            String effectiveRequirementId = matchingService.resolveRequirementId(requestId, requirementId);
            var result = matchingService.matchResources(requestId, effectiveRequirementId);
            return ResponseEntity.ok(Map.of(
                    "requirementId", result.getRequirementId(),
                    "candidates", result.getCandidates(),
                    "explanation", result.getExplanation()
            ));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/allocations")
    public ResponseEntity<?> createAllocation(@RequestBody AllocationRequest request, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));
        boolean isAdmin = user.getRoles().contains(Role.ADMIN);
        if (!isAdmin && !user.getRoles().contains(Role.RESOURCE_PROVIDER)) {
            return ResponseEntity.status(403).body(Map.of("error", "Only a provider can create an allocation"));
        }

        // A provider may reserve only its own stock.
        if (!isAdmin) {
            Resource resource = request.getResourceId() == null ? null
                    : resourceRepository.findById(request.getResourceId()).orElse(null);
            if (resource == null) {
                return ResponseEntity.badRequest().body(Map.of("error", "Resource not found"));
            }
            if (!user.getId().equals(resource.getProviderId())) {
                return ResponseEntity.status(403).body(Map.of("error", "Not authorized for this resource"));
            }
        }

        try {
            var allocation = matchingService.createAllocation(request);
            return ResponseEntity.ok(allocation);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/allocations")
    public ResponseEntity<?> getProviderAllocations(Authentication authentication,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));
        if (!user.getRoles().contains(Role.RESOURCE_PROVIDER) && !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized"));
        }

        String providerId = user.getProviderProfile() != null && user.getProviderProfile().isActive()
                ? user.getId() : null;

        if (providerId == null && user.getRoles().contains(Role.ADMIN)) {
            providerId = "ALL";
        }

        if (providerId == null) {
            return ResponseEntity.status(404).body(Map.of("error", "No active provider profile"));
        }

        Page<AllocationResponse> allocations = matchingService.getProviderAllocations(providerId, page, size);
        return ResponseEntity.ok(Map.of(
                "content", allocations.getContent(),
                "page", allocations.getNumber(),
                "size", allocations.getSize(),
                "total_elements", allocations.getTotalElements(),
                "total_pages", allocations.getTotalPages()
        ));
    }
}
