package com.needbridge.backend.service;

import com.needbridge.backend.model.AuditLog;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.AuditLogRepository;
import com.needbridge.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    public void log(Authentication authentication, String action, String resourceType, String resourceId, String details) {
        if (authentication == null) return;
        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);
        String userId = user != null ? user.getId() : null;

        AuditLog log = AuditLog.builder()
                .userId(userId)
                .username(username)
                .action(action)
                .resourceType(resourceType)
                .resourceId(resourceId)
                .details(details)
                .outcome(AuditLog.AuditOutcome.SUCCESS)
                .createdAt(Instant.now())
                .build();
        auditLogRepository.save(log);
    }

    public void logFailure(Authentication authentication, String action, String resourceType, String resourceId, String reason) {
        if (authentication == null) return;
        String username = authentication.getName();
        User user = userRepository.findByUsername(username).orElse(null);
        String userId = user != null ? user.getId() : null;

        AuditLog log = AuditLog.builder()
                .userId(userId)
                .username(username)
                .action(action)
                .resourceType(resourceType)
                .resourceId(resourceId)
                .details(reason)
                .outcome(AuditLog.AuditOutcome.FAILURE)
                .createdAt(Instant.now())
                .build();
        auditLogRepository.save(log);
    }
}
