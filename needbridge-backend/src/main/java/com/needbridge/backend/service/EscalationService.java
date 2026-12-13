package com.needbridge.backend.service;

import com.needbridge.backend.model.EscalationRecord;
import com.needbridge.backend.repository.EscalationRecordRepository;
import com.needbridge.backend.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class EscalationService {

    private final EscalationRecordRepository escalationRecordRepository;
    private final NotificationService notificationService;

    public Page<EscalationRecord> getByRequestId(String requestId, int page, int size) {
        return escalationRecordRepository.findByRequestId(requestId, PageRequest.of(page, size));
    }

    public Page<EscalationRecord> getOpenEscalations(int page, int size) {
        return escalationRecordRepository.findByStatus(EscalationRecord.EscalationStatus.OPEN, PageRequest.of(page, size));
    }

    public List<EscalationRecord> getOpenEscalations() {
        return escalationRecordRepository.findByStatus(EscalationRecord.EscalationStatus.OPEN);
    }

    public EscalationRecord escalateRequest(String requestId, String userId, String reason, EscalationRecord.EscalationLevel level) {
        EscalationRecord existing = escalationRecordRepository.findByRequestIdAndLevelAndStatus(
                requestId, level, EscalationRecord.EscalationStatus.OPEN).orElse(null);

        if (existing != null) {
            return existing;
        }

        EscalationRecord escalation = new EscalationRecord();
        escalation.setRequestId(requestId);
        escalation.setEscalatorUserId(userId);
        escalation.setEscalateReason(reason);
        escalation.setLevel(level);
        escalation.setStatus(EscalationRecord.EscalationStatus.OPEN);
        escalation.setCreatedAt(Instant.now());
        escalation.setExpiresAt(Instant.now().plusSeconds(86400 * 7));

        escalation = escalationRecordRepository.save(escalation);
        return escalation;
    }

    public EscalationRecord resolveEscalation(String escalationId, String resolutionNotes, String resolvedBy) {
        EscalationRecord escalation = escalationRecordRepository.findById(escalationId)
                .orElseThrow(() -> new RuntimeException("Escalation not found"));

        escalation.setStatus(EscalationRecord.EscalationStatus.RESOLVED);
        escalation.setResolutionNotes(resolutionNotes);
        escalation.setResolvedBy(resolvedBy);
        escalation.setResolvedAt(Instant.now());

        return escalationRecordRepository.save(escalation);
    }
}
