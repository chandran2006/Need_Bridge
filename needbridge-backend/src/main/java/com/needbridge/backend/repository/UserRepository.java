package com.needbridge.backend.repository;

import com.needbridge.backend.model.Role;
import com.needbridge.backend.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByUsername(String username);
    Optional<User> findByEmail(String email);
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
    long countByRolesContaining(Role role);
    List<User> findByRolesContaining(Role role);
    long countByVerificationStatus(String verificationStatus);
}
