package com.smartserve.notification.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.smartserve.notification.entity.NotificationPreference;

import jakarta.persistence.LockModeType;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, Long> {
    Optional<NotificationPreference> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from NotificationPreference p where p.user.id = :userId")
    Optional<NotificationPreference> findByUserIdForUpdate(@Param("userId") Long userId);
}
