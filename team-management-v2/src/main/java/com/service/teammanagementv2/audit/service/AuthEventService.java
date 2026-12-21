package com.service.teammanagementv2.audit.service;

import com.service.teammanagementv2.audit.domain.AuthEvent;
import com.service.teammanagementv2.audit.repository.AuthEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AuthEventService {

    private final AuthEventRepository repository;

    public AuthEventService(AuthEventRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long userId, String username, String eventType, String outcome,
                       String reasonCode, String ipAddress, String userAgent) {
        repository.save(new AuthEvent(userId, username, eventType, outcome, reasonCode,
                ipAddress, userAgent, Instant.now()));
    }
}
