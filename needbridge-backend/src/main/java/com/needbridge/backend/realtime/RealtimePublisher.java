package com.needbridge.backend.realtime;

import com.needbridge.backend.model.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Publishes real-time events to the permitted destinations.
 *
 * Destinations and who may subscribe to them:
 * - /topic/admin/events            ADMIN only
 * - /topic/role/{ROLE}             one role (ADMIN may read all)
 * - /topic/user/{username}         the owner, or an ADMIN
 * - /topic/public/updates          any signed-in user, safe aggregate data only
 *
 * Publishing never throws: a WebSocket failure must not undo a saved request.
 * The REST API stays the source of truth.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public void toAdmin(String eventType, String entityId, String status, Map<String, Object> data) {
        send("/topic/admin/events", RealtimeEvent.of(eventType, entityId, status, "ADMIN", data));
    }

    public void toRole(Role role, String eventType, String entityId, String status, Map<String, Object> data) {
        if (role == null) return;
        send("/topic/role/" + role.name(),
                RealtimeEvent.of(eventType, entityId, status, "ROLE:" + role.name(), data));
    }

    public void toUser(String username, String eventType, String entityId, String status, Map<String, Object> data) {
        if (username == null || username.isBlank()) return;
        send("/topic/user/" + username,
                RealtimeEvent.of(eventType, entityId, status, "USER:" + username, data));
    }

    public void toPublic(String eventType, String entityId, String status, Map<String, Object> data) {
        send("/topic/public/updates", RealtimeEvent.of(eventType, entityId, status, "PUBLIC", data));
    }

    public void toAdminAndRoles(String eventType, String entityId, String status,
                                Map<String, Object> data, Role... roles) {
        toAdmin(eventType, entityId, status, data);
        for (Role role : roles) {
            toRole(role, eventType, entityId, status, data);
        }
    }

    private void send(String destination, RealtimeEvent event) {
        try {
            messagingTemplate.convertAndSend(destination, event);
        } catch (Exception e) {
            log.warn("Real-time event {} to {} failed: {}", event.eventType(), destination, e.getMessage());
        }
    }
}
