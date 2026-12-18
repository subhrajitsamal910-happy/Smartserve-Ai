package com.smartserve.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.smartserve.entity.IdentityVerificationRecord;

public interface IdentityVerificationRecordRepository extends JpaRepository<IdentityVerificationRecord, Long> {
    Optional<IdentityVerificationRecord> findByVerificationReferenceAndEmail(String verificationReference, String email);
}
