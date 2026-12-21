package com.service.teammanagementv2.notification.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
public class DeviceFingerprintService {

    private final byte[] secret;

    public DeviceFingerprintService(
            @Value("${app.notifications.device-fingerprint-secret:}") String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("DEVICE_FINGERPRINT_SECRET must be configured");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String tokenHash(String token) {
        return digest("SHA-256", token.getBytes(StandardCharsets.UTF_8));
    }

    public String sessionFingerprint(String sessionId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(sessionId.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to fingerprint notification session", exception);
        }
    }

    private String digest(String algorithm, byte[] value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(value));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Hash algorithm unavailable", exception);
        }
    }
}
