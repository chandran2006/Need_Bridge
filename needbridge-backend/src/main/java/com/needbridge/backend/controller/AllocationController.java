package com.needbridge.backend.controller;

import com.needbridge.backend.dto.MatchingDtos.*;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.security.JwtService;
import com.needbridge.backend.model.Allocation;
import com.needbridge.backend.service.ProofStorageService;
import com.needbridge.backend.service.ResourceMatchingService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/allocations")
@RequiredArgsConstructor
public class AllocationController {

    private final ResourceMatchingService matchingService;
    private final UserRepository userRepository;
    private final RequestRepository requestRepository;
    private final ProofStorageService proofStorageService;
    private final JwtService jwtService;

    /**
     * The allocations that belong to the signed-in user. An admin sees all,
     * a provider sees its own stock, and a volunteer sees its assignments plus
     * the open PENDING deliveries. The dashboard reads this list, so it never
     * needs the provider-only endpoint.
     */
    @GetMapping
    public ResponseEntity<?> getMyAllocations(Authentication authentication,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        Page<?> allocations = matchingService.getAllocationsForUser(user, page, size);
        return ResponseEntity.ok(Map.of(
                "content", allocations.getContent(),
                "page", allocations.getNumber(),
                "size", allocations.getSize(),
                "total_elements", allocations.getTotalElements(),
                "total_pages", allocations.getTotalPages()));
    }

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

    /**
     * Moves a delivery to PICKED_UP or IN_TRANSIT. The service checks the
     * allowed transitions, so a caller cannot skip steps.
     */
    @PatchMapping("/{id}/status")
    public ResponseEntity<?> updateDeliveryStatus(@PathVariable String id,
                                                  @RequestBody Map<String, String> body,
                                                  Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        var existing = matchingService.getAllocation(id);
        if (existing == null) return ResponseEntity.notFound().build();
        if (!mayActOnDelivery(user, existing.getProviderId(), existing.getVolunteerId())) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized for this delivery"));
        }

        try {
            return ResponseEntity.ok(matchingService.updateDeliveryStatus(
                    id, body.get("status"), authentication.getName()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** A volunteer or the owning provider reports a delivery problem. */
    @PatchMapping("/{id}/problem")
    public ResponseEntity<?> reportProblem(@PathVariable String id,
                                           @RequestBody Map<String, String> body,
                                           Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        var existing = matchingService.getAllocation(id);
        if (existing == null) return ResponseEntity.notFound().build();
        if (!mayActOnDelivery(user, existing.getProviderId(), existing.getVolunteerId())) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized for this delivery"));
        }

        try {
            return ResponseEntity.ok(matchingService.reportProblem(
                    id, body.get("problem"), authentication.getName()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Uploads one delivery proof file (JPEG, PNG, WebP or PDF, up to 2 MB). */
    @PostMapping(value = "/{id}/proof", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadProof(@PathVariable String id,
                                         @RequestParam("file") MultipartFile file,
                                         Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        var existing = matchingService.getAllocation(id);
        if (existing == null) return ResponseEntity.notFound().build();
        if (!mayActOnDelivery(user, existing.getProviderId(), existing.getVolunteerId())) {
            return ResponseEntity.status(403).body(Map.of("error", "Not authorized for this delivery"));
        }

        try {
            var stored = proofStorageService.store(file, id);
            return ResponseEntity.ok(matchingService.attachProof(
                    id, stored.fileName(), stored.contentType(), authentication.getName()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /** Serves the proof file to the parties of the allocation only. */
    @GetMapping("/{id}/proof")
    public ResponseEntity<?> downloadProof(@PathVariable String id, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));
        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        Allocation allocation = matchingService.findEntity(id);
        if (allocation == null) return ResponseEntity.notFound().build();
        boolean allowed = user.getRoles().contains(Role.ADMIN)
                || user.getId().equals(allocation.getProviderId())
                || user.getId().equals(allocation.getVolunteerId())
                || requestOwnerMatches(allocation.getRequestId(), user.getId());
        if (!allowed) return ResponseEntity.status(403).body(Map.of("error", "Not authorized"));
        if (allocation.getProofFileName() == null) return ResponseEntity.notFound().build();

        try {
            Path path = proofStorageService.resolve(allocation.getProofFileName());
            if (!Files.exists(path)) return ResponseEntity.notFound().build();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"proof\"")
                    .contentType(MediaType.parseMediaType(
                            allocation.getProofContentType() != null
                                    ? allocation.getProofContentType()
                                    : proofStorageService.contentTypeFor(allocation.getProofFileName())))
                    .body(new FileSystemResource(path));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private boolean mayActOnDelivery(User user, String providerId, String volunteerId) {
        if (user.getRoles().contains(Role.ADMIN)) return true;
        return user.getId().equals(providerId) || user.getId().equals(volunteerId);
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

        var existing = matchingService.getAllocation(id);
        if (existing == null) return ResponseEntity.notFound().build();
        if (!isAdmin && existing.getVolunteerId() != null
                && !existing.getVolunteerId().equals(user.getId())) {
            return ResponseEntity.status(403)
                    .body(Map.of("error", "Delivery is assigned to another volunteer"));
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

        // Only the assigned volunteer or the provider that owns the stock may
        // dispatch this delivery. An admin may dispatch any delivery.
        if (!user.getRoles().contains(Role.ADMIN)) {
            var existing = matchingService.getAllocation(id);
            if (existing == null) return ResponseEntity.notFound().build();
            boolean isAssignee = user.getId().equals(existing.getVolunteerId());
            boolean isOwner = user.getId().equals(existing.getProviderId());
            if (!isAssignee && !isOwner) {
                return ResponseEntity.status(403).body(Map.of("error", "Not authorized for this delivery"));
            }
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

        // The assigned volunteer and the provider that owns the stock may
        // complete this delivery. An admin may complete any delivery.
        if (!user.getRoles().contains(Role.ADMIN)) {
            var existing = matchingService.getAllocation(id);
            if (existing == null) return ResponseEntity.notFound().build();
            boolean isAssignee = user.getId().equals(existing.getVolunteerId());
            boolean isOwner = user.getId().equals(existing.getProviderId());
            if (!isAssignee && !isOwner) {
                return ResponseEntity.status(403).body(Map.of("error", "Not authorized for this delivery"));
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
