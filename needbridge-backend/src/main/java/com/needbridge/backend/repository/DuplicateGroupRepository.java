package com.needbridge.backend.repository;

import com.needbridge.backend.model.DuplicateGroup;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DuplicateGroupRepository extends MongoRepository<DuplicateGroup, String> {
    Page<DuplicateGroup> findByStatus(DuplicateGroup.DuplicateStatus status, Pageable pageable);
    List<DuplicateGroup> findByPrimaryRequestId(String primaryRequestId);
}
