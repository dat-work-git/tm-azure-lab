package com.service.teammanagementv2.notification.service;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.push", name = "enabled", havingValue = "true")
public class FirebasePushSender implements PushSender {

    private final FirebaseMessaging firebaseMessaging;

    public FirebasePushSender(FirebaseMessaging firebaseMessaging) {
        this.firebaseMessaging = firebaseMessaging;
    }

    @Override
    public void send(String token, String title, String body, String targetPath) {
        Message message = Message.builder()
                .setToken(token)
                .putData("title", title)
                .putData("body", body)
                .putData("path", targetPath)
                .build();
        try {
            firebaseMessaging.send(message);
        } catch (FirebaseMessagingException exception) {
            String code = exception.getMessagingErrorCode() == null
                    ? "FCM_ERROR" : exception.getMessagingErrorCode().name();
            boolean invalid = "UNREGISTERED".equals(code) || "INVALID_ARGUMENT".equals(code);
            boolean retryable = !invalid && ("INTERNAL".equals(code) || "UNAVAILABLE".equals(code)
                    || "QUOTA_EXCEEDED".equals(code));
            throw new PushSendException(code, retryable, invalid, exception);
        }
    }
}
