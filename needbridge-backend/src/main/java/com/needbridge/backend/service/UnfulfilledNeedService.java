package com.needbridge.backend.service;

import com.needbridge.backend.model.EscalationRecord;
import com.needbridge.backend.model.Fulfilment;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.repository.EscalationRecordRepository;
import com.needbridge.backend.repository.FulfilmentRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class UnfulfilledNeedService {

    private final RequestRepository requestRepository;
    private final EscalationRecordRepository escalationRecordRepository;
    private final FulfilmentRepository fulfilmentRepository;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;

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
        if (unfulfilled >= requirement.getRequiredQuantity() * 0.5) {
            return "SIGNIFICANT_GAP";
        }
        return "MODERATE";
    }

    public void processUnfulfilledNeeds() {
        List<UnfulfilledNeed> needs = scanUnfulfilledNeeds();
        for (UnfulfilledNeed need : needs) {
            boolean shouldEscalate = shouldEscalate(need);
            if (shouldEscalate) {
                escalateNeed(need);
            }
        }
    }

    private boolean shouldEscalate(UnfulfilledNeed need) {
        if (need.urgency.equals("CRITICAL_OVERDUE") || need.urgency.equals("HIGH_URGENCY")) {
            // Check if we already have an open escalation
            return escalationRecordRepository.findByRequestIdAndLevelAndStatus(
                            need.requestId, EscalationRecord.EscalationLevel.LEVEL_2,
                            EscalationRecord.EscalationStatus.OPEN)
                    .isEmpty();
        }
        return false;
    }

    private void escalateNeed(UnfulfilledNeed need) {
        EscalationRecord escalation = new EscalationRecord();
        escalation.setRequestId(need.requestId);
        escalation.setEscalateReason(String.format("Unfulfilled need for %s (%s): %d of %d required still outstanding",
                need.itemName, need.category, need.unfulfilledQuantity, need.requiredQuantity));
        escalation.setLevel(EscalationRecord.EscalationLevel.LEVEL_2);
        escalation.setStatus(EscalationRecord.EscalationStatus.OPEN);
        escalation.setCreatedAt(Instant.now());
        escalation.setExpiresAt(Instant.now().plusSeconds(86400 * 7)); // 7 days

        escalation = escalationRecordRepository.save(escalation);

        // Create notification via NotificationService
        // We need user IDs - for now, broadcast to admin topic
        messagingTemplate.convertAndSend("/topic/admin/escalations", Map.of(
                "type", "NEED_UNFULFILLED",
                "requestId", need.requestId,
                "requirementId", need.requirementId,
                "unfulfilledQuantity", need.unfulfilledQuantity,
                "category", need.category,
                "urgency", need.urgency,
                "escalationId", escalation.getId()
        ));
    }
}
