package com.needbridge.backend.realtime;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One real-time event sent over STOMP.
 *
 * Every event carries an eventId so clients can drop duplicates after a
 * reconnect or a retry, and a version so clients can ignore an older update
 * that arrives after a newer one. The data map must hold display-safe fields
 * only: no passwords, tokens, phone numbers or precise private coordinates.
 */
public record RealtimeEvent(
        String eventId,
        String eventType,
        String entityType,
        String entityId,
        Instant timestamp,
        long version,
        String status,
        String audience,
        Map<String, Object> data
) {
    /** One counter for the whole process, so versions grow in publish order. */
    private static final AtomicLong SEQUENCE = new AtomicLong();

    public static RealtimeEvent of(String eventType, String entityId, String status,
                                   String audience, Map<String, Object> data) {
        return new RealtimeEvent(
                UUID.randomUUID().toString(),
                eventType,
                entityTypeOf(eventType),
                entityId,
                Instant.now(),
                SEQUENCE.incrementAndGet(),
                status,
                audience,
                data == null ? Map.of() : data
        );
    }

    /** Groups an event under the record type it describes. */
    static String entityTypeOf(String eventType) {
        if (eventType == null) return "UNKNOWN";
        if (eventType.equals("RESOURCE_DISPATCHED")) return "ALLOCATION";
        if (eventType.startsWith("REQUEST_") || eventType.startsWith("UNFULFILLED_")) return "REQUEST";
        if (eventType.startsWith("ALLOCATION_") || eventType.equals("VOLUNTEER_ASSIGNED")) return "ALLOCATION";
        if (eventType.startsWith("RESOURCE_")) return "RESOURCE";
        if (eventType.startsWith("DELIVERY_") || eventType.startsWith("FULFILMENT_")) return "FULFILMENT";
        if (eventType.startsWith("NOTIFICATION_")) return "NOTIFICATION";
        if (eventType.startsWith("USER_")) return "USER";
        return "UNKNOWN";
    }
}
