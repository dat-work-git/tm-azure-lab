package com.service.teammanagementv2.notification.repository;

import com.service.teammanagementv2.notification.domain.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByRecipientUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    Optional<Notification> findByIdAndRecipientUserId(Long id, Long userId);

    Optional<Notification> findByRecipientUserIdAndTypeAndReferenceDate(Long userId, String type, LocalDate date);

    long countByRecipientUserIdAndReadAtIsNullAndResolvedAtIsNull(Long userId);

    @Modifying
    @Query(value = "insert into app.notifications (recipient_user_id, type, title, body, target_path, reference_date, created_at) " +
            "values (:userId, 'DAILY_REPORT_REMINDER', :title, :body, '/daily-reports', :date, :createdAt) " +
            "on conflict (recipient_user_id, type, reference_date) where type = 'DAILY_REPORT_REMINDER' do nothing",
            nativeQuery = true)
    int insertDailyReportReminderIfAbsent(@Param("userId") Long userId, @Param("title") String title,
                                          @Param("body") String body, @Param("date") LocalDate date,
                                          @Param("createdAt") java.time.Instant createdAt);

    @Modifying
    @Query("update Notification notification set notification.resolvedAt = :at, notification.readAt = coalesce(notification.readAt, :at) " +
            "where notification.recipientUserId = :userId and notification.type = :type " +
            "and notification.referenceDate = :date and notification.resolvedAt is null")
    int resolveReminder(@Param("userId") Long userId, @Param("type") String type,
                        @Param("date") LocalDate date, @Param("at") java.time.Instant at);
}
