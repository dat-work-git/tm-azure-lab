package com.service.teammanagementv2.notification.repository;

import com.service.teammanagementv2.notification.domain.NotificationPushDelivery;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface NotificationPushDeliveryRepository extends JpaRepository<NotificationPushDelivery, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@jakarta.persistence.QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select delivery from NotificationPushDelivery delivery where " +
            "((delivery.status = 'PENDING' or delivery.status = 'FAILED') and delivery.nextAttemptAt <= :now) " +
            "or (delivery.status = 'SENDING' and delivery.leasedUntil < :now) order by delivery.nextAttemptAt asc")
    List<NotificationPushDelivery> lockNextBatch(@Param("now") Instant now, Pageable pageable);

    List<NotificationPushDelivery> findByNotificationId(Long notificationId);

    List<NotificationPushDelivery> findByDevice_IdAndStatusIn(Long deviceId, Collection<String> statuses);

    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"notification", "device"})
    Optional<NotificationPushDelivery> findById(Long id);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update NotificationPushDelivery delivery set delivery.status = 'SKIPPED', delivery.leasedUntil = null " +
            "where delivery.status in ('PENDING', 'FAILED')")
    int skipAllPending();
}
