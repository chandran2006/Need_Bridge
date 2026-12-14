package com.needbridge.backend.repository;

import com.needbridge.backend.model.Allocation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AllocationRepository extends MongoRepository<Allocation, String> {

    Page<Allocation> findByRequestId(String requestId, Pageable pageable);
    Page<Allocation> findByProviderId(String providerId, Pageable pageable);
    Page<Allocation> findByVolunteerId(String volunteerId, Pageable pageable);
    List<Allocation> findByRequestIdAndRequirementId(String requestId, String requirementId);
    Optional<Allocation> findByRequestIdAndResourceId(String requestId, String resourceId);
    List<Allocation> findByStatus(Allocation.AllocationStatus status);
    Page<Allocation> findByStatus(Allocation.AllocationStatus status, Pageable pageable);
    Page<Allocation> findByStatusIn(List<Allocation.AllocationStatus> statuses, Pageable pageable);

    /**
     * The delivery work of one volunteer: every allocation assigned to that
     * volunteer, plus the PENDING allocations no volunteer has taken yet.
     * Allocations of other volunteers stay hidden.
     */
    @Query("{ $or: [ { 'volunteerId': ?0 }, { 'status': 'PENDING', 'volunteerId': null } ] }")
    Page<Allocation> findVolunteerQueue(String volunteerId, Pageable pageable);
}
