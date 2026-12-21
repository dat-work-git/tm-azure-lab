package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.config.SessionLifetimeProperties;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class SessionRevocationService {

    static final String REVOKED_SESSION_KEY_PREFIX = "tm:v2:session:revoked-session:";

    private final FindByIndexNameSessionRepository<? extends Session> sessionRepository;
    private final StringRedisTemplate redisTemplate;
    private final SessionLifetimeProperties sessionLifetimeProperties;

    public SessionRevocationService(
            FindByIndexNameSessionRepository<? extends Session> sessionRepository,
            StringRedisTemplate redisTemplate,
            SessionLifetimeProperties sessionLifetimeProperties
    ) {
        this.sessionRepository = sessionRepository;
        this.redisTemplate = redisTemplate;
        this.sessionLifetimeProperties = sessionLifetimeProperties;
    }

    public boolean isRevoked(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(revokedSessionKey(sessionId)));
        } catch (DataAccessException exception) {
            throw new BusinessException(ErrorCode.SESSION_STORE_UNAVAILABLE);
        }
    }

    public void revokeAll(String username) {
        try {
            Map<String, ? extends Session> sessions = sessionRepository.findByPrincipalName(username);
            List<String> sessionIds = new ArrayList<>(sessions.keySet());
            for (String sessionId : sessionIds) {
                redisTemplate.opsForValue().set(
                        revokedSessionKey(sessionId),
                        "1",
                        sessionLifetimeProperties.getAbsoluteLifetime()
                );
            }
            sessionIds.forEach(sessionRepository::deleteById);
        } catch (DataAccessException exception) {
            throw new BusinessException(ErrorCode.SESSION_STORE_UNAVAILABLE);
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof CurrentUser currentUser
                && currentUser.getUsername().equalsIgnoreCase(username)) {
            SecurityContextHolder.clearContext();
        }
    }

    private String revokedSessionKey(String sessionId) {
        return REVOKED_SESSION_KEY_PREFIX + sessionId;
    }
}
