package com.needbridge.backend.repository;

import com.needbridge.backend.model.Request;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface RequestRepository extends MongoRepository<Request, String> {

    Page<Request> findByRequesterId(String requesterId, Pageable pageable);

    Page<Request> findByStatus(Request.RequestStatus status, Pageable pageable);

    List<Request> findByRequesterIdAndStatusIn(String requesterId, List<Request.RequestStatus> statuses);

    @Query("{ 'status': 'ACTIVE', 'priority': { $in: [?0, ?1] } }")
    List<Request> findUrgentRequests(Request.Priority first, Request.Priority second);

    List<Request> findByStatusAndUpdatedAtBefore(Request.RequestStatus status, Instant date);

    @Query("{ 'location': { $nearSphere: { $geometry: { type: 'Point', coordinates: [?0, ?1] }, $maxDistance: ?2 } } }")
    List<Request> findNearbyRequests(double longitude, double latitude, double maxDistanceMeters);

    Optional<Request> findByDuplicateCandidatesContaining(String candidateId);

    @Query("{ 'status': { $in: ['PENDING', 'ACTIVE', 'IN_PROGRESS', 'PARTIALLY_FULFILLED'] }, 'verifiedDeliveredQuantity': { $exists: false } }")
    List<Request> findOpenRequests();

    long countByStatusIn(List<Request.RequestStatus> statuses);
    long countByStatus(Request.RequestStatus status);
    long countByPriority(Request.Priority priority);

    Page<Request> findByStatusAndPriority(Request.RequestStatus status, Request.Priority priority, Pageable pageable);
    Page<Request> findByPriority(Request.Priority priority, Pageable pageable);

    /** Requests the duplicate detector flagged and an administrator has not cleared yet. */
    Page<Request> findByDuplicateSuspectedTrue(Pageable pageable);
}
