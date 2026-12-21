package com.service.teammanagementv2.audit.controller;

import com.service.teammanagementv2.audit.dto.AuditLogResponse;
import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.common.security.UserRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/service/audit-logs")
public class AuditController {

    private final AuditService auditService;
    private final CurrentUserProvider currentUserProvider;

    public AuditController(AuditService auditService, CurrentUserProvider currentUserProvider) {
        this.auditService = auditService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    public List<AuditLogResponse> list(
            @RequestParam(value = "entityType", required = false) String entityType,
            @RequestParam(value = "entityId", required = false) Long entityId,
            @RequestParam(value = "size", defaultValue = "50") int size
    ) {
        UserRole role = currentUserProvider.getRequiredUser().getRole();
        if (!role.hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        return auditService.list(entityType, entityId, size);
    }
}
