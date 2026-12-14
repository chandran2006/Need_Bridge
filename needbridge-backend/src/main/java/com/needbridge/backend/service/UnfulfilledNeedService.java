package com.needbridge.backend.service;

import com.needbridge.backend.model.EscalationRecord;
import com.needbridge.backend.model.Fulfilment;
import com.needbridge.backend.model.Notification;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.realtime.RealtimePublisher;
import com.needbridge.backend.repository.EscalationRecordRepository;
import com.needbridge.backend.repository.FulfilmentRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Finds needs that are still outstanding and tells administrators about them.
 *
 * An open escalation record acts as the cooldown key, so the same need is
 * not alerted twice while an administrator has not handled it yet.
 * Only verified deliveries reduce the outstanding quantity.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UnfulfilledNeedService {

    private final RequestRepository requestRepository;
    private final EscalationRecordRepository escalationRecordRepository;
    private final FulfilmentRepository fulfilmentRepository;
    private final NotificationService notificationService;
    private final RealtimePublisher realtimePublisher;

    /** Sleeps between two scans. 10 minutes unless configured otherwise. */
    @Value("${app.unfulfilled.scan-interval-ms:600000}")
    private long scanIntervalMs;

    public void setScanIntervalMs(long scanIntervalMs) {
        this.scanIntervalMs = scanIntervalMs;
    }

    public record UnfulfilledNeed(String requestId, String requirementId, int requiredQuantity,
                                   int fulfilledQuantity, int unfulfilledQuantity, String category,
                                   String itemName, String status, Instant lastActivity, String urgency) {}

    public List<UnfulfilledNeed> scanUnfulfilledNeeds() {
        List<Request> openRequests = requestRepository.findOpenRequests();
        List<UnfulfilledNeed> result = new ArrayList<>();

        for (Request request : openRequests) {
            if (request.getRequirements() == null) continue;
            for (Requirement requirement : request.getRequirements()) {
                int fulfilled = verifiedDelivered(request.getId(), requirement.getId());
                int unfulfilled = Math.max(0, requirement.getRequiredQuantity() - fulfilled);
                if (unfulfilled > 0) {
                    String urgency = calculateUrgency(request, requirement, unfulfilled);
                    result.add(new UnfulfilledNeed(
                            request.getId(),
                            requirement.getId(),
                            requirement.getRequiredQuantity(),
                            fulfilled,
                            unfulfilled,
                            requirement.getCategory(),
                            requirement.getItemName(),
                            request.getStatus().name(),
                            request.getUpdatedAt(),
                            urgency
                    ));
                }
            }
        }

        return result;
    }

    private int verifiedDelivered(String requestId, String requirementId) {
        if (requirementId == null) return 0;
        return fulfilmentRepository.findByRequestIdAndRequirementId(requestId, requirementId)
                .stream()
                .filter(f -> f.getStatus() == Fulfilment.FulfilmentStatus.DELIVERED
                        || f.getStatus() == Fulfilment.FulfilmentStatus.CONFIRMED)
                .mapToInt(Fulfilment::getDeliveredQuantity)
                .sum();
    }

    private String calculateUrgency(Request request, Requirement requirement, int unfulfilled) {
        if (request.getCreatedAt() == null) {
            return "MODERATE";
        }
        Duration waiting = Duration.between(request.getCreatedAt(), Instant.now());
        long hours = waiting.toHours();

        if (request.getPriority() == Request.Priority.CRITICAL && hours > 24) {
            return "CRITICAL_OVERDUE";
        }
        if (request.getPriority() == Request.Priority.CRITICAL && hours > 12) {
            return "HIGH_URGENCY";
        }
        if (request.getPriority() == Request.Priority.HIGH && hours > 48) {
            return "HIGH_URGENCY";
        }
        // A large gap only matters once the need has waited a while; otherwise
        // every brand-new request would alert on the first scan.
        if (hours >= 6 && unfulfilled >= requirement.getRequiredQuantity() * 0.5) {
            return "SIGNIFICANT_GAP";
        }
        return "MODERATE";
    }

    public void processUnfulfilledNeeds() {
        List<UnfulfilledNeed> needs = scanUnfulfilledNeeds();
        for (UnfulfilledNeed need : needs) {
            if (shouldEscalate(need)) {
                escalateNeed(need);
            }
        }
    }

    /**
     * Runs in the background. The scan is deliberately best-effort: an error in
     * one cycle must not stop the next one.
     */
    @Scheduled(initialDelayString = "${app.unfulfilled.scan-interval-ms:600000}",
            fixedDelayString = "${app.unfulfilled.scan-interval-ms:600000}")
    public void scheduledScan() {
        try {
            processUnfulfilledNeeds();
        } catch (Exception e) {
            log.warn("Unfulfilled need scan failed: {}", e.getMessage());
        }
    }

    private boolean shouldEscalate(UnfulfilledNeed need) {
        if (need.urgency().equals("CRITICAL_OVERDUE") || need.urgency().equals("HIGH_URGENCY")
                || need.urgency().equals("SIGNIFICANT_GAP")) {
            // One open escalation per request is the cooldown: no repeat alert
            // while an administrator has not handled the previous one.
            return escalationRecordRepository.findByRequestIdAndLevelAndStatus(
                            need.requestId(), EscalationRecord.EscalationLevel.LEVEL_2,
                            EscalationRecord.EscalationStatus.OPEN)
                    .isEmpty();
        }
        return false;
    }

    private void escalateNeed(UnfulfilledNeed need) {
        EscalationRecord escalation = new EscalationRecord();
        escalation.setRequestId(need.requestId());
        escalation.setEscalateReason(String.format("Unfulfilled need for %s (%s): %d of %d required still outstanding",
                need.itemName(), need.category(), need.unfulfilledQuantity(), need.requiredQuantity()));
        escalation.setLevel(EscalationRecord.EscalationLevel.LEVEL_2);
        escalation.setStatus(EscalationRecord.EscalationStatus.OPEN);
        escalation.setCreatedAt(Instant.now());
        escalation.setExpiresAt(Instant.now().plusSeconds(86400 * 7)); // 7 days

        escalation = escalationRecordRepository.save(escalation);

        // Persist the alert for every administrator, then push it live.
        try {
            notificationService.notifyAdmins(Notification.NotificationType.NEED_UNFULFILLED,
                    "Unfulfilled need",
                    String.format("%s needs %d more %s (%s)",
                            need.itemName(), need.unfulfilledQuantity(),
                            need.category() != null ? need.category() : "items",
                            need.urgency()),
                    need.requestId(), "REQUEST");
        } catch (Exception e) {
            log.warn("Unfulfilled notification for request {} failed: {}", need.requestId(), e.getMessage());
        }

        Map<String, Object> payload = Map.of(
                "requestId", need.requestId(),
                "requirementId", need.requirementId() != null ? need.requirementId() : "",
                "requiredQuantity", need.requiredQuantity(),
                "fulfilledQuantity", need.fulfilledQuantity(),
                "unfulfilledQuantity", need.unfulfilledQuantity(),
                "category", need.category() != null ? need.category() : "",
                "itemName", need.itemName() != null ? need.itemName() : "",
                "urgency", need.urgency(),
                "escalationId", escalation.getId() != null ? escalation.getId() : "");
        realtimePublisher.toAdmin("UNFULFILLED_NEED_ALERT", need.requestId(),
                need.urgency(), payload);
    }
}
