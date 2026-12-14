package com.needbridge.backend.controller;

import com.needbridge.backend.dto.ResourceDtos.*;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.service.ResourceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/resources")
@RequiredArgsConstructor
public class ResourceController {

    private final ResourceService resourceService;
    private final UserRepository userRepository;
    private final JwtService jwtService;

    @PostMapping
    public ResponseEntity<?> createResource(@Valid @RequestBody CreateResourceRequest request, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));
        if (user.getProviderProfile() == null || !user.getProviderProfile().isActive()) {
            return ResponseEntity.status(403).body(Map.of("error", "Provider account not active"));
        }

        ResourceResponse resource = resourceService.createResource(user.getId(), request);
        return ResponseEntity.ok(resource);
    }

    @GetMapping
    public ResponseEntity<?> getResources(Authentication authentication,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) String status) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));
        if (user.getRoles().contains(Role.ADMIN)) {
            Page<ResourceResponse> resources = resourceService.getAllResources(page, size, category, status);
            return ResponseEntity.ok(toPaginated(resources, page, size));
        }

        Page<ResourceResponse> resources = resourceService.getByProviderId(user.getId(), page, size);
        return ResponseEntity.ok(toPaginated(resources, page, size));
    }

    @GetMapping("/nearby")
    public ResponseEntity<?> getNearbyResources(
            @RequestParam double longitude,
            @RequestParam double latitude,
            @RequestParam(defaultValue = "50000") double maxDistanceMeters,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        List<NearbyResourceResponse> resources = resourceService.findNearbyResources(longitude, latitude, maxDistanceMeters);
        int total = resources.size();
        int from = page * size;
        int to = Math.min(from + size, total);
        List<NearbyResourceResponse> content;
        if (from >= total) {
            content = List.of();
        } else {
            content = resources.subList(from, to);
        }
        return ResponseEntity.ok(Map.of(
                "content", content,
                "page", page,
                "size", size,
                "total_elements", total,
                "total_pages", (int) Math.ceil((double) total / size)
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getResource(@PathVariable String id) {
        ResourceResponse resource = resourceService.findById(id);
        if (resource == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(resource);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateResource(@PathVariable String id, @Valid @RequestBody UpdateResourceRequest request, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        ResourceResponse existing = resourceService.findById(id);
        if (existing == null) return ResponseEntity.notFound().build();
        if (!user.getRoles().contains(Role.ADMIN) && !user.getId().equals(existing.getProviderId())) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized"));
        }

        ResourceResponse resource = resourceService.updateResource(id, request);
        if (resource == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(resource);
    }

    @PatchMapping("/{id}/availability")
    public ResponseEntity<?> updateAvailability(@PathVariable String id, @RequestBody Map<String, String> request, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);

        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));
        if (!user.getRoles().contains(Role.RESOURCE_PROVIDER) && !user.getRoles().contains(Role.ADMIN)) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized"));
        }

        ResourceResponse existing = resourceService.findById(id);
        if (existing == null) return ResponseEntity.notFound().build();
        if (!user.getRoles().contains(Role.ADMIN) && !user.getId().equals(existing.getProviderId())) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized for this resource"));
        }

        String status = request.get("status");
        if (status == null) return ResponseEntity.badRequest().body(Map.of("error", "Status required"));

        ResourceResponse resource = resourceService.updateAvailability(id, status);
        if (resource == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(resource);
    }

    @GetMapping("/available")
    public ResponseEntity<?> getAvailableResources(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String category) {
        Page<ResourceResponse> resources = resourceService.getAvailableResources(page, size, category);
        return ResponseEntity.ok(toPaginated(resources, page, size));
    }

    private Map<String, Object> toPaginated(Page<ResourceResponse> page, int pageNum, int pageSize) {
        return Map.of(
                "content", page.getContent(),
                "page", page.getNumber(),
                "size", page.getSize(),
                "total_elements", page.getTotalElements(),
                "total_pages", page.getTotalPages(),
                "first", page.isFirst(),
                "last", page.isLast()
        );
    }
}
