package com.needbridge.backend.service.notification;

import com.needbridge.backend.model.Notification;
import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import com.needbridge.backend.realtime.RealtimePublisher;
import com.needbridge.backend.repository.NotificationRepository;
import com.needbridge.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final RealtimePublisher realtimePublisher;

    /**
     * Saves the notification, then pushes it to the owner's private topic.
     * The destination is /topic/user/{username}, which WebSocketAuthHandler
     * opens only for that user (and for admins).
     */
    public Notification createNotification(String userId, Notification.NotificationType type,
                                           String title, String message,
                                           String referenceId, String referenceType) {
        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setType(type);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setReferenceId(referenceId);
        notification.setReferenceType(referenceType);
        notification.setRead(false);
        notification.setCreatedAt(Instant.now());
        notification = notificationRepository.save(notification);

        String username = userRepository.findById(userId).map(User::getUsername).orElse(null);
        if (username != null) {
            realtimePublisher.toUser(username, "NOTIFICATION_CREATED", notification.getId(),
                    notification.getRead() ? "READ" : "UNREAD",
                    Map.of(
                            "notificationId", notification.getId(),
                            "title", notification.getTitle(),
                            "message", notification.getMessage(),
                            "type", notification.getType() != null ? notification.getType().name() : "SYSTEM",
                            "referenceId", notification.getReferenceId() != null ? notification.getReferenceId() : "",
                            "referenceType", notification.getReferenceType() != null ? notification.getReferenceType() : ""
                    ));
        }

        return notification;
    }

    /** Sends the same notification to every administrator. */
    public void notifyAdmins(Notification.NotificationType type, String title, String message,
                             String referenceId, String referenceType) {
        for (User admin : userRepository.findByRolesContaining(Role.ADMIN)) {
            createNotification(admin.getId(), type, title, message, referenceId, referenceType);
        }
    }

    public Page<Notification> getByUserId(String userId, int page, int size) {
        return notificationRepository.findByUserId(userId, PageRequest.of(page, size));
    }

    public List<Notification> getRecentByUserId(String userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public long getUnreadCount(String userId) {
        return notificationRepository.countByUserIdAndRead(userId, false);
    }

    public void markAsRead(String notificationId) {
        notificationRepository.findById(notificationId).ifPresent(notification -> {
            notification.setRead(true);
            notification.setReadAt(Instant.now());
            notificationRepository.save(notification);
        });
    }

    /** Marks every notification of one user as read. */
    public int markAllAsRead(String userId) {
        List<Notification> unread = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(notification -> !notification.getRead())
                .toList();
        for (Notification notification : unread) {
            notification.setRead(true);
            notification.setReadAt(Instant.now());
            notificationRepository.save(notification);
        }
        return unread.size();
    }
}
