package com.smartserve.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.smartserve.entity.PasswordResetRecord;

import jakarta.persistence.LockModeType;

public interface PasswordResetRecordRepository extends JpaRepository<PasswordResetRecord, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetRecord> findTopByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("select r from PasswordResetRecord r where r.resetTokenHash = :hash")
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetRecord> findByResetTokenHashForUpdate(@Param("hash") String hash);
}
