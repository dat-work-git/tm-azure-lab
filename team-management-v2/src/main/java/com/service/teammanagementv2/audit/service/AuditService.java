package com.service.teammanagementv2.audit.service;

import com.service.teammanagementv2.audit.domain.AuditLog;
import com.service.teammanagementv2.audit.dto.AuditLogResponse;
import com.service.teammanagementv2.audit.repository.AuditLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.util.UUID;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void record(Long actorUserId, String action, String entityType, Long entityId,
                       Map<String, Object> oldData, Map<String, Object> newData, String requestId,
                       String ipAddress, String userAgent) {
        ServletRequestAttributes attributes = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes requestAttributes
                ? requestAttributes : null;
        if (attributes != null) {
            if (requestId == null || requestId.isBlank()) {
                requestId = attributes.getRequest().getHeader("X-Request-ID");
            }
            if (ipAddress == null || ipAddress.isBlank()) {
                ipAddress = attributes.getRequest().getRemoteAddr();
            }
            if (userAgent == null || userAgent.isBlank()) {
                userAgent = attributes.getRequest().getHeader("User-Agent");
            }
        }
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }
        repository.save(new AuditLog(actorUserId, action, entityType, entityId, oldData, newData,
                requestId, ipAddress, userAgent, Instant.now()));
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> list(String entityType, Long entityId, int size) {
        PageRequest page = PageRequest.of(0, Math.min(Math.max(size, 1), 100));
        List<AuditLog> logs;
        if (entityType != null && entityId != null) {
            logs = repository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc(entityType, entityId, page);
        } else if (entityType != null) {
            logs = repository.findByEntityTypeOrderByCreatedAtDesc(entityType, page);
        } else if (entityId != null) {
            logs = repository.findByEntityIdOrderByCreatedAtDesc(entityId, page);
        } else {
            logs = repository.findAllByOrderByCreatedAtDesc(page);
        }
        return logs.stream().map(AuditLogResponse::new).toList();
    }
}
