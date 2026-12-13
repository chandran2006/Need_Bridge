package com.needbridge.backend.controller;

import com.needbridge.backend.model.Notification;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.NotificationRepository;
import com.needbridge.backend.repository.UserRepository;
import com.needbridge.backend.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationRepository notificationRepository;
    private final NotificationService notificationService;
    private final UserRepository userRepository;

    @GetMapping
    public ResponseEntity<?> getNotifications(Authentication authentication,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        Page<Notification> notifications = notificationRepository.findByUserId(user.getId(), PageRequest.of(page, size));
        return ResponseEntity.ok(Map.of(
                "content", notifications.getContent(),
                "page", notifications.getNumber(),
                "size", notifications.getSize(),
                "total_elements", notifications.getTotalElements(),
                "total_pages", notifications.getTotalPages(),
                "unread_count", notificationRepository.countByUserIdAndRead(user.getId(), false)
        ));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<?> markAsRead(@PathVariable String id, Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        notificationRepository.findById(id).ifPresent(notification -> {
            if (notification.getUserId().equals(user.getId())) {
                notification.setRead(true);
                notification.setReadAt(java.time.Instant.now());
                notificationRepository.save(notification);
            }
        });

        return ResponseEntity.ok(Map.of("status", "read"));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<?> markAllAsRead(Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        int updated = notificationService.markAllAsRead(user.getId());
        return ResponseEntity.ok(Map.of("status", "read", "updated", updated));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<?> getUnreadCount(Authentication authentication) {
        if (authentication == null) return ResponseEntity.status(401).body(Map.of("error", "Not authenticated"));

        User user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "User not found"));

        long count = notificationRepository.countByUserIdAndRead(user.getId(), false);
        return ResponseEntity.ok(Map.of("unread_count", count));
    }
}
