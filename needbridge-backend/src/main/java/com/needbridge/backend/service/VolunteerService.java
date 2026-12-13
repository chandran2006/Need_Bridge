package com.needbridge.backend.service;

import com.needbridge.backend.model.Allocation;
import com.needbridge.backend.repository.AllocationRepository;
import com.needbridge.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class VolunteerService {

    private final AllocationRepository allocationRepository;
    private final UserRepository userRepository;

    public Page<Allocation> getVolunteerAssignments(String volunteerId, int page, int size) {
        return allocationRepository.findByVolunteerId(volunteerId, PageRequest.of(page, size));
    }

    public List<Allocation> getVolunteerAssignments(String volunteerId) {
        return allocationRepository.findByVolunteerId(volunteerId, PageRequest.of(0, 100)).getContent();
    }

    public List<Allocation> getActiveAssignments(String volunteerId) {
        return allocationRepository.findByVolunteerId(volunteerId, PageRequest.of(0, 100))
                .getContent()
                .stream()
                .filter(a -> a.getStatus() == Allocation.AllocationStatus.PENDING ||
                        a.getStatus() == Allocation.AllocationStatus.ACCEPTED ||
                        a.getStatus() == Allocation.AllocationStatus.DISPATCHED)
                .toList();
    }
}
