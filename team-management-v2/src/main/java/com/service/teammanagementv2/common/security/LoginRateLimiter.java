package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.config.LoginRateLimitProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;

@Service
public class LoginRateLimiter {

    private static final String KEY_PREFIX = "tm:v2:ratelimit:login:";

    private final StringRedisTemplate redisTemplate;
    private final LoginRateLimitProperties properties;

    public LoginRateLimiter(StringRedisTemplate redisTemplate, LoginRateLimitProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    public void checkAllowed(String username, String clientIp) {
        for (String key : keys(username, clientIp)) {
            String value = redisTemplate.opsForValue().get(key);
            if (value != null && Integer.parseInt(value) >= properties.getMaxAttempts()) {
                throw new BusinessException(ErrorCode.AUTH_RATE_LIMITED);
            }
        }
    }

    public void registerFailure(String username, String clientIp) {
        for (String key : keys(username, clientIp)) {
            Long attempts = redisTemplate.opsForValue().increment(key);
            if (attempts != null && attempts == 1L) {
                Duration window = properties.getWindow();
                redisTemplate.expire(key, window);
            }
        }
    }

    public void clear(String username, String clientIp) {
        keys(username, clientIp).forEach(redisTemplate::delete);
    }

    private java.util.List<String> keys(String username, String clientIp) {
        String normalizedUsername = username == null ? "unknown" : username.trim().toLowerCase(Locale.ROOT);
        String normalizedIp = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp;
        return java.util.List.of(KEY_PREFIX + "user:" + normalizedUsername,
                KEY_PREFIX + "ip:" + normalizedIp);
    }
}
