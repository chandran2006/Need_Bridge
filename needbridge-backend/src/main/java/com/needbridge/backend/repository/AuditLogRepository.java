package com.needbridge.backend.repository;

import com.needbridge.backend.model.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditLogRepository extends MongoRepository<AuditLog, String> {
    Page<AuditLog> findByUserId(String userId, Pageable pageable);
    Page<AuditLog> findByResourceType(String resourceType, Pageable pageable);
    List<AuditLog> findTop100ByOrderByCreatedAtDesc();
    List<AuditLog> findByResourceTypeAndResourceIdOrderByCreatedAtAsc(String resourceType, String resourceId);
}
