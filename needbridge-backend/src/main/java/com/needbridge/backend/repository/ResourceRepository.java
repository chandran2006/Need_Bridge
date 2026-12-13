package com.needbridge.backend.repository;

import com.needbridge.backend.model.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface ResourceRepository extends MongoRepository<Resource, String> {

    Page<Resource> findByProviderId(String providerId, Pageable pageable);

    @Query("{ 'category': ?0, 'status': { $in: ['AVAILABLE', 'RESERVED'] }, 'availableQuantity': { $gt: 0 } }")
    Page<Resource> findAvailableByCategory(String category, Pageable pageable);

    @Query("{ 'providerId': ?0, 'category': ?1, 'availableQuantity': { $gte: ?2 }, 'status': 'AVAILABLE' }")
    List<Resource> findForAllocation(String providerId, String category, int quantity);

    @Query("{ 'status': { $in: ['AVAILABLE', 'RESERVED'] }, 'availableQuantity': { $gt: 0 }, 'verified': true, 'expiryDate': { $gt: ?0 } }")
    Page<Resource> findVerifiedAvailableResources(Instant now, Pageable pageable);

    @Query("{ 'location': { $nearSphere: { $geometry: { type: 'Point', coordinates: [?0, ?1] }, $maxDistance: ?2 } }, 'status': 'AVAILABLE', 'availableQuantity': { $gt: 0 } }")
    List<Resource> findNearbyResources(double longitude, double latitude, double maxDistanceMeters);

    long countByStatusIn(List<Resource.ResourceAvailability> statuses);
    long countByProviderIdAndStatus(String providerId, Resource.ResourceAvailability status);

    Page<Resource> findByCategory(String category, Pageable pageable);
    Page<Resource> findByStatus(Resource.ResourceAvailability status, Pageable pageable);
    Page<Resource> findByCategoryAndStatus(String category, Resource.ResourceAvailability status, Pageable pageable);
}
