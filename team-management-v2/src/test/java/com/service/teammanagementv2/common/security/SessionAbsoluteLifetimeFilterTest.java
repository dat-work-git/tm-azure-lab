package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.config.SessionLifetimeProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class SessionAbsoluteLifetimeFilterTest {

    private static final Instant NOW = Instant.parse("2026-09-11T00:00:00Z");

    @Test
    void expiresSessionAtThreeDayAbsoluteLimit() {
        SessionAbsoluteLifetimeFilter filter = filter(Duration.ofDays(3));

        assertThat(filter.isExpired(NOW.minus(Duration.ofDays(3)))).isTrue();
        assertThat(filter.isExpired(NOW.minus(Duration.ofDays(3)).plusMillis(1))).isFalse();
    }

    private SessionAbsoluteLifetimeFilter filter(Duration lifetime) {
        SessionLifetimeProperties properties = new SessionLifetimeProperties();
        properties.setAbsoluteLifetime(lifetime);
        return new SessionAbsoluteLifetimeFilter(
                properties,
                null,
                null,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }
}
