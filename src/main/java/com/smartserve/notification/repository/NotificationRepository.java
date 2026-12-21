package com.smartserve.notification.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.smartserve.notification.entity.Notification;
import com.smartserve.notification.enums.NotificationType;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    Page<Notification> findAllByRecipientIdAndDeletedAtIsNull(Long recipientId, Pageable pageable);
    Page<Notification> findAllByRecipientIdAndReadFalseAndDeletedAtIsNull(Long recipientId, Pageable pageable);
    Page<Notification> findAllByRecipientIdAndReadAndDeletedAtIsNull(Long recipientId, boolean read, Pageable pageable);
    long countByRecipientIdAndReadFalseAndDeletedAtIsNull(Long recipientId);
    Optional<Notification> findByIdAndRecipientIdAndDeletedAtIsNull(Long id, Long recipientId);
    boolean existsByEventKey(String eventKey);
    boolean existsByRecipientIdAndNotificationType(Long recipientId, NotificationType notificationType);

    @Modifying(clearAutomatically = true)
    @Query("update Notification n set n.read = true, n.readAt = :readAt where n.recipient.id = :recipientId and n.read = false and n.deletedAt is null")
    int markAllRead(@Param("recipientId") Long recipientId, @Param("readAt") java.time.LocalDateTime readAt);
}
