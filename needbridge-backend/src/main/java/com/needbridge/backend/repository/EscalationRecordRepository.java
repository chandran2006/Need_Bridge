package com.needbridge.backend.repository;

import com.needbridge.backend.model.EscalationRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EscalationRecordRepository extends MongoRepository<EscalationRecord, String> {
    Page<EscalationRecord> findByRequestId(String requestId, Pageable pageable);
    List<EscalationRecord> findByStatus(EscalationRecord.EscalationStatus status);
    Page<EscalationRecord> findByStatus(EscalationRecord.EscalationStatus status, Pageable pageable);
    List<EscalationRecord> findByStatusAndExpiresAtBefore(EscalationRecord.EscalationStatus status, java.time.Instant expiresAt);
    Optional<EscalationRecord> findByRequestIdAndLevelAndStatus(String requestId, EscalationRecord.EscalationLevel level, EscalationRecord.EscalationStatus status);
}
