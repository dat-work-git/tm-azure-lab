package com.service.teammanagementv2.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.push")
public class PushProperties {

    private boolean enabled;
    private String firebaseServiceAccountJson;
    private long workerDelay = 15000L;
}
