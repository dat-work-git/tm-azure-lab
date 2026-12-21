package com.service.teammanagementv2.audit.dto;

import com.service.teammanagementv2.audit.domain.AuditLog;
import lombok.Getter;

import java.time.Instant;

@Getter
public class AuditLogResponse {

    private final Long id;
    private final Long actorUserId;
    private final String action;
    private final String entityType;
    private final Long entityId;
    private final Object oldData;
    private final Object newData;
    private final String requestId;
    private final String ipAddress;
    private final String userAgent;
    private final Instant createdAt;

    public AuditLogResponse(AuditLog auditLog) {
        this.id = auditLog.getId();
        this.actorUserId = auditLog.getActorUserId();
        this.action = auditLog.getAction();
        this.entityType = auditLog.getEntityType();
        this.entityId = auditLog.getEntityId();
        this.oldData = auditLog.getOldData();
        this.newData = auditLog.getNewData();
        this.requestId = auditLog.getRequestId();
        this.ipAddress = auditLog.getIpAddress();
        this.userAgent = auditLog.getUserAgent();
        this.createdAt = auditLog.getCreatedAt();
    }
}
