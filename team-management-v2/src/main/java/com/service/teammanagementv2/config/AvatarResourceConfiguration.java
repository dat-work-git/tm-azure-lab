package com.service.teammanagementv2.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.time.Duration;

@Configuration
@ConditionalOnProperty(name = "app.avatar.storage-type", havingValue = "local", matchIfMissing = true)
public class AvatarResourceConfiguration implements WebMvcConfigurer {

    private final Path avatarDirectory;

    public AvatarResourceConfiguration(
            @Value("${app.avatar.storage-dir:./var/avatars}") String storageDirectory
    ) {
        this.avatarDirectory = Path.of(storageDirectory).toAbsolutePath().normalize().resolve("v2").normalize();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = avatarDirectory.toUri().toString();
        if (!location.endsWith("/")) {
            location += "/";
        }
        registry.addResourceHandler("/avatars/v2/**")
                .addResourceLocations(location)
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic());
    }
}
