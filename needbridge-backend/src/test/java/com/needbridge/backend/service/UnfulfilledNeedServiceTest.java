package com.needbridge.backend.service;

import com.needbridge.backend.model.EscalationRecord;
import com.needbridge.backend.model.Notification;
import com.needbridge.backend.model.Request;
import com.needbridge.backend.model.Requirement;
import com.needbridge.backend.realtime.RealtimePublisher;
import com.needbridge.backend.repository.EscalationRecordRepository;
import com.needbridge.backend.repository.FulfilmentRepository;
import com.needbridge.backend.repository.RequestRepository;
import com.needbridge.backend.service.notification.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UnfulfilledNeedServiceTest {

    @Mock RequestRepository requestRepository;
    @Mock EscalationRecordRepository escalationRecordRepository;
    @Mock FulfilmentRepository fulfilmentRepository;
    @Mock NotificationService notificationService;
    @Mock RealtimePublisher realtimePublisher;

    @InjectMocks UnfulfilledNeedService service;

    private Request criticalRequestWaitingTwoDays() {
        Request request = new Request();
        request.setId("req-1");
        request.setRequesterId("user-1");
        request.setTitle("Food for 25 families");
        request.setCategory("Food");
        request.setPriority(Request.Priority.CRITICAL);
        request.setStatus(Request.RequestStatus.ACTIVE);
        request.setCreatedAt(Instant.now().minusSeconds(60 * 60 * 48));
        request.setUpdatedAt(Instant.now());

        Requirement requirement = new Requirement();
        requirement.setId("item-1");
        requirement.setCategory("Food");
        requirement.setItemName("Food packets");
        requirement.setRequiredQuantity(50);
        request.setRequirements(List.of(requirement));
        return request;
    }

    @Test
    void overdueCriticalNeedCreatesEscalationThenAlertAndNotification() {
        when(requestRepository.findOpenRequests()).thenReturn(List.of(criticalRequestWaitingTwoDays()));
        when(fulfilmentRepository.findByRequestIdAndRequirementId("req-1", "item-1")).thenReturn(List.of());
        when(escalationRecordRepository.findByRequestIdAndLevelAndStatus(
                eq("req-1"), eq(EscalationRecord.EscalationLevel.LEVEL_2),
                eq(EscalationRecord.EscalationStatus.OPEN))).thenReturn(Optional.empty());
        when(escalationRecordRepository.save(any(EscalationRecord.class))).thenAnswer(inv -> {
            EscalationRecord record = inv.getArgument(0);
            record.setId("esc-1");
            return record;
        });

        service.processUnfulfilledNeeds();

        InOrder order = inOrder(escalationRecordRepository, notificationService, realtimePublisher);
        order.verify(escalationRecordRepository).save(any(EscalationRecord.class));
        order.verify(notificationService).notifyAdmins(eq(Notification.NotificationType.NEED_UNFULFILLED),
                anyString(), anyString(), eq("req-1"), eq("REQUEST"));
        order.verify(realtimePublisher).toAdmin(eq("UNFULFILLED_NEED_ALERT"), eq("req-1"),
                eq("CRITICAL_OVERDUE"), any());
    }

    @Test
    void openEscalationStopsRepeatAlerts() {
        when(requestRepository.findOpenRequests()).thenReturn(List.of(criticalRequestWaitingTwoDays()));
        when(fulfilmentRepository.findByRequestIdAndRequirementId("req-1", "item-1")).thenReturn(List.of());
        EscalationRecord open = new EscalationRecord();
        open.setId("esc-1");
        when(escalationRecordRepository.findByRequestIdAndLevelAndStatus(
                eq("req-1"), eq(EscalationRecord.EscalationLevel.LEVEL_2),
                eq(EscalationRecord.EscalationStatus.OPEN))).thenReturn(Optional.of(open));

        service.processUnfulfilledNeeds();

        verify(escalationRecordRepository, never()).save(any(EscalationRecord.class));
        verifyNoInteractions(notificationService);
        verifyNoInteractions(realtimePublisher);
    }

    @Test
    void freshRequestIsNotAlerted() {
        Request fresh = criticalRequestWaitingTwoDays();
        fresh.setCreatedAt(Instant.now().minusSeconds(60 * 60));
        when(requestRepository.findOpenRequests()).thenReturn(List.of(fresh));
        when(fulfilmentRepository.findByRequestIdAndRequirementId("req-1", "item-1")).thenReturn(List.of());

        service.processUnfulfilledNeeds();

        verify(escalationRecordRepository, never()).save(any(EscalationRecord.class));
        verifyNoInteractions(realtimePublisher);
    }
}
