package com.service.teammanagementv2.notification.service;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.service.teammanagementv2.config.PushProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

@Configuration
@ConditionalOnProperty(prefix = "app.push", name = "enabled", havingValue = "true")
public class FirebasePushConfiguration {

    @Bean
    FirebaseApp firebaseApp(PushProperties properties) throws Exception {
        if (properties.getFirebaseServiceAccountJson() == null || properties.getFirebaseServiceAccountJson().isBlank()) {
            throw new IllegalStateException("FIREBASE_SERVICE_ACCOUNT_JSON is required when APP_PUSH_ENABLED=true");
        }
        FirebaseApp existing = FirebaseApp.getApps().stream()
                .filter(app -> FirebaseApp.DEFAULT_APP_NAME.equals(app.getName()))
                .findFirst().orElse(null);
        if (existing != null) return existing;
        GoogleCredentials credentials = GoogleCredentials.fromStream(new ByteArrayInputStream(
                properties.getFirebaseServiceAccountJson().getBytes(StandardCharsets.UTF_8)));
        return FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(credentials).build());
    }

    @Bean
    FirebaseMessaging firebaseMessaging(FirebaseApp firebaseApp) {
        return FirebaseMessaging.getInstance(firebaseApp);
    }
}
