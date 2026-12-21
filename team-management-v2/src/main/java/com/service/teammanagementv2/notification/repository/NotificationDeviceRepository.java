package com.service.teammanagementv2.notification.repository;

import com.service.teammanagementv2.notification.domain.NotificationDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationDeviceRepository extends JpaRepository<NotificationDevice, Long> {

    Optional<NotificationDevice> findByTokenHash(String tokenHash);

    List<NotificationDevice> findByUserIdAndDisabledAtIsNullAndExpiresAtAfter(Long userId, Instant now);

    List<NotificationDevice> findByUserIdAndSessionFingerprintAndDisabledAtIsNull(Long userId, String fingerprint);

    List<NotificationDevice> findByUserIdAndDisabledAtIsNull(Long userId);

    @Modifying
    @Query(value = "insert into app.notification_devices (user_id, token_hash, fcm_token, session_fingerprint, device_label, last_seen_at, expires_at) " +
            "values (:userId, :tokenHash, :token, :fingerprint, :label, :now, :expiresAt) " +
            "on conflict (token_hash) do update set user_id = excluded.user_id, fcm_token = excluded.fcm_token, " +
            "session_fingerprint = excluded.session_fingerprint, device_label = excluded.device_label, " +
            "last_seen_at = excluded.last_seen_at, expires_at = excluded.expires_at, disabled_at = null",
            nativeQuery = true)
    int upsertDevice(@Param("userId") Long userId, @Param("tokenHash") String tokenHash,
                     @Param("token") String token, @Param("fingerprint") String fingerprint,
                     @Param("label") String label, @Param("now") Instant now,
                     @Param("expiresAt") Instant expiresAt);
}
