package com.service.teammanagementv2.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.config.SessionLifetimeProperties;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionRevocationServiceTest {

    @AfterEach
    void clearSecurityContext() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void marksEverySessionBeforeDeletingThem() {
        @SuppressWarnings("unchecked")
        FindByIndexNameSessionRepository<Session> repository = mock(FindByIndexNameSessionRepository.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(repository.findByPrincipalName("alice")).thenReturn(Map.of(
                "session-1", mock(Session.class),
                "session-2", mock(Session.class)
        ));

        SessionRevocationService service = new SessionRevocationService(
                repository, redisTemplate, new SessionLifetimeProperties());

        service.revokeAll("alice");

        verify(values).set(eq(SessionRevocationService.REVOKED_SESSION_KEY_PREFIX + "session-1"),
                eq("1"), eq(Duration.ofDays(3)));
        verify(values).set(eq(SessionRevocationService.REVOKED_SESSION_KEY_PREFIX + "session-2"),
                eq("1"), eq(Duration.ofDays(3)));
        verify(repository).deleteById("session-1");
        verify(repository).deleteById("session-2");
    }

    @Test
    void failsClosedWhenRedisCannotEnumerateSessions() {
        @SuppressWarnings("unchecked")
        FindByIndexNameSessionRepository<Session> repository = mock(FindByIndexNameSessionRepository.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(repository.findByPrincipalName("alice"))
                .thenThrow(new DataAccessResourceFailureException("redis down"));
        SessionRevocationService service = new SessionRevocationService(
                repository, redisTemplate, new SessionLifetimeProperties());

        assertThatThrownBy(() -> service.revokeAll("alice"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.SESSION_STORE_UNAVAILABLE));
    }

    @Test
    void detectsRevocationMarkerInRedis() {
        @SuppressWarnings("unchecked")
        FindByIndexNameSessionRepository<Session> repository = mock(FindByIndexNameSessionRepository.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.hasKey(SessionRevocationService.REVOKED_SESSION_KEY_PREFIX + "session-1"))
                .thenReturn(true);
        SessionRevocationService service = new SessionRevocationService(
                repository, redisTemplate, new SessionLifetimeProperties());

        assertThat(service.isRevoked("session-1")).isTrue();
    }
}
