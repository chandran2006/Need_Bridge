package com.needbridge.backend.realtime;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * One real-time event sent over STOMP.
 *
 * Every event carries an eventId so clients can drop duplicates after a
 * reconnect or a retry. The data map must hold display-safe fields only:
 * no passwords, tokens, phone numbers or precise private coordinates.
 */
public record RealtimeEvent(
        String eventId,
        String eventType,
        String entityId,
        Instant timestamp,
        String status,
        String audience,
        Map<String, Object> data
) {
    public static RealtimeEvent of(String eventType, String entityId, String status,
                                   String audience, Map<String, Object> data) {
        return new RealtimeEvent(
                UUID.randomUUID().toString(),
                eventType,
                entityId,
                Instant.now(),
                status,
                audience,
                data == null ? Map.of() : data
        );
    }
}
