package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.config.LoginRateLimitProperties;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginRateLimiterTest {

    @Test
    void rejectsWhenTheRedisCounterReachesTheConfiguredLimit() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("tm:v2:ratelimit:login:user:alice")).thenReturn("5");

        LoginRateLimitProperties properties = new LoginRateLimitProperties();
        properties.setMaxAttempts(5);
        properties.setWindow(Duration.ofMinutes(15));
        LoginRateLimiter limiter = new LoginRateLimiter(redis, properties);

        assertThatThrownBy(() -> limiter.checkAllowed("Alice", "127.0.0.1"))
                .isInstanceOf(BusinessException.class);
    }
}
