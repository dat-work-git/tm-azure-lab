package com.service.teammanagementv2.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.session")
public class SessionLifetimeProperties {

    private Duration absoluteLifetime = Duration.ofDays(3);
}
