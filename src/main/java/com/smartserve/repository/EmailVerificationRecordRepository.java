package com.smartserve.repository;

import java.util.Optional;
import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import com.smartserve.entity.EmailVerificationRecord;

public interface EmailVerificationRecordRepository extends JpaRepository<EmailVerificationRecord, Long> {
    @Query(value = "select * from email_verification_records where token_hash=:hash and email=:email for update", nativeQuery = true)
    Optional<EmailVerificationRecord> findByTokenHashAndEmailForUpdate(@Param("hash") String hash, @Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerificationRecord> findTopByEmailOrderByCreatedAtDesc(String email);

    java.util.List<EmailVerificationRecord> findAllByEmailAndConsumedAtIsNull(String email);

    long countByEmailAndLastSentAtAfter(String email, LocalDateTime since);
}
