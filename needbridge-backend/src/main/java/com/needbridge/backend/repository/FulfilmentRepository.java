package com.needbridge.backend.repository;

import com.needbridge.backend.model.Fulfilment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface FulfilmentRepository extends MongoRepository<Fulfilment, String> {

    Page<Fulfilment> findByRequestId(String requestId, Pageable pageable);
    Page<Fulfilment> findByProviderId(String providerId, Pageable pageable);

    List<Fulfilment> findByRequestIdAndRequirementId(String requestId, String requirementId);
    Optional<Fulfilment> findByRequestIdAndRequirementIdAndAllocationId(String requestId, String requirementId, String allocationId);

    Page<Fulfilment> findByStatus(Fulfilment.FulfilmentStatus status, Pageable pageable);

    long countByStatus(Fulfilment.FulfilmentStatus status);

    long countByStatusIn(List<Fulfilment.FulfilmentStatus> statuses);

    List<Fulfilment> findByStatusAndUpdatedAtBefore(Fulfilment.FulfilmentStatus status, Instant updatedAt);
}
