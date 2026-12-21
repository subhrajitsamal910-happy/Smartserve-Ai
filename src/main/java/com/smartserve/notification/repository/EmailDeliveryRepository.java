package com.smartserve.notification.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.smartserve.notification.entity.EmailDelivery;

import jakarta.persistence.LockModeType;

public interface EmailDeliveryRepository extends JpaRepository<EmailDelivery, Long> {
    boolean existsByEventKey(String eventKey);

    @Query("select d.id from EmailDelivery d where (d.status in ('PENDING','FAILED') and d.nextAttemptAt <= :now) or (d.status = 'PROCESSING' and d.lastAttemptAt <= :staleBefore) order by d.nextAttemptAt, d.id")
    List<Long> findDueIds(@Param("now") LocalDateTime now, @Param("staleBefore") LocalDateTime staleBefore, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from EmailDelivery d where d.id = :id")
    Optional<EmailDelivery> findByIdForUpdate(@Param("id") Long id);
}
