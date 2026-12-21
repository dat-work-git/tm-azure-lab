package com.service.teammanagementv2.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.bootstrap.demo")
public class DemoDataProperties {

    private boolean enabled;
    private String password;
}
