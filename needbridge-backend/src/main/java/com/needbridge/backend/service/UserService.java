package com.needbridge.backend.service;

import com.needbridge.backend.model.AuditLog;
import com.needbridge.backend.model.User;
import com.needbridge.backend.repository.AuditLogRepository;
import com.needbridge.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogRepository auditLogRepository;

    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    public Optional<User> findById(String id) {
        return userRepository.findById(id);
    }

    public boolean existsByUsername(String username) {
        return userRepository.existsByUsername(username);
    }

    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    public User createUser(User user) {
        user.setCreatedAt(Instant.now());
        user.setUpdatedAt(Instant.now());
        return userRepository.save(user);
    }

    public User updateUser(User user) {
        user.setUpdatedAt(Instant.now());
        return userRepository.save(user);
    }

    public List<User> findAll() {
        return userRepository.findAll();
    }

    public long count() {
        return userRepository.count();
    }

    public long countByRole(String role) {
        return userRepository.findAll().stream()
                .filter(u -> u.getRoles().stream().anyMatch(r -> r.name().equals(role)))
                .count();
    }

    public long countByVerificationStatus(String status) {
        return userRepository.findAll().stream()
                .filter(u -> status.equals(u.getVerificationStatus()))
                .count();
    }

    public long countActiveProviders() {
        return userRepository.findAll().stream()
                .filter(u -> u.getProviderProfile() != null && u.getProviderProfile().isActive())
                .count();
    }

    public long countActiveVolunteers() {
        return userRepository.findAll().stream()
                .filter(u -> u.getVolunteerProfile() != null && "AVAILABLE".equals(u.getVolunteerProfile().getStatus()))
                .count();
    }
}
