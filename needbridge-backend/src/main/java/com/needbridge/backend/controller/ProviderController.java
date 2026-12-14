package com.needbridge.backend.controller;

import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Provider availability settings. A provider can pause new opportunities and
 * set its preferred search radius, and can update its own contact details.
 * Only the signed-in provider account can change its own settings.
 */
@RestController
@RequestMapping("/api/v1/provider")
@RequiredArgsConstructor
public class ProviderController {

    private final UserRepository userRepository;

    @GetMapping("/settings")
    public ResponseEntity<?> getSettings(Authentication authentication) {
        User user = currentProvider(authentication);
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "Provider access required"));

        User.ProviderProfile profile = user.getProviderProfile() != null
                ? user.getProviderProfile() : new User.ProviderProfile();
        return ResponseEntity.ok(Map.of(
                "username", user.getUsername(),
                "organizationName", profile.getOrganizationName() != null ? profile.getOrganizationName() : "",
                "contactPerson", profile.getContactPerson() != null ? profile.getContactPerson() : "",
                "phone", profile.getPhone() != null ? profile.getPhone() : "",
                "active", profile.isActive(),
                "verificationStatus", profile.getVerificationStatus() != null
                        ? profile.getVerificationStatus() : "PENDING",
                "acceptingAllocations", profile.isAcceptingAllocations(),
                "serviceRadiusMeters", profile.getServiceRadiusMeters()));
    }

    @PutMapping("/settings")
    public ResponseEntity<?> updateSettings(@RequestBody Map<String, Object> body,
                                            Authentication authentication) {
        User user = currentProvider(authentication);
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "Provider access required"));

        if (user.getProviderProfile() == null) {
            user.setProviderProfile(new User.ProviderProfile());
        }
        User.ProviderProfile profile = user.getProviderProfile();

        try {
            if (body.containsKey("organizationName")) {
                profile.setOrganizationName(text(body.get("organizationName"), 120));
            }
            if (body.containsKey("contactPerson")) {
                profile.setContactPerson(text(body.get("contactPerson"), 120));
            }
            if (body.containsKey("phone")) {
                profile.setPhone(text(body.get("phone"), 30));
            }
            if (body.containsKey("acceptingAllocations")) {
                Object value = body.get("acceptingAllocations");
                if (!(value instanceof Boolean accepting)) {
                    return ResponseEntity.badRequest()
                            .body(Map.of("error", "acceptingAllocations must be true or false"));
                }
                profile.setAcceptingAllocations(accepting);
            }
            if (body.containsKey("serviceRadiusMeters")) {
                double radius = Double.parseDouble(String.valueOf(body.get("serviceRadiusMeters")));
                if (radius < 1000 || radius > 200000) {
                    return ResponseEntity.badRequest()
                            .body(Map.of("error", "serviceRadiusMeters must be between 1000 and 200000"));
                }
                profile.setServiceRadiusMeters(radius);
            }
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "serviceRadiusMeters must be a number"));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }

        userRepository.save(user);
        return getSettings(authentication);
    }

    private User currentProvider(Authentication authentication) {
        if (authentication == null) return null;
        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null || user.getRoles() == null) return null;
        return user.getRoles().contains(Role.RESOURCE_PROVIDER) ? user : null;
    }

    private String text(Object value, int maxLength) {
        String text = value == null ? "" : String.valueOf(value).trim();
        if (text.length() > maxLength) {
            throw new RuntimeException("A value is longer than " + maxLength + " characters");
        }
        return text;
    }
}
