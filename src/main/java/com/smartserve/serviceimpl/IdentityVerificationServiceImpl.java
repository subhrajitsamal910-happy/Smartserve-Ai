package com.smartserve.serviceimpl;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;

import com.smartserve.entity.IdentityVerificationRecord;
import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.exception.IdentityVerificationException;
import com.smartserve.repository.IdentityVerificationRecordRepository;
import com.smartserve.service.IdentityVerificationService;

@Service
public class IdentityVerificationServiceImpl implements IdentityVerificationService {
    private final IdentityVerificationRecordRepository repository;

    public IdentityVerificationServiceImpl(IdentityVerificationRecordRepository repository) {
        this.repository = repository;
    }

    @Override
    public void validateVerifiedIdentity(String email, String verificationReference) {
        if (verificationReference == null || verificationReference.isBlank()) {
            throw new IdentityVerificationException("Aadhaar identity verification is required.");
        }
        IdentityVerificationRecord record = repository
                .findByVerificationReferenceAndEmail(verificationReference, email.trim().toLowerCase())
                .orElseThrow(() -> new IdentityVerificationException("Identity verification reference is invalid."));
        if (record.getStatus() != IdentityVerificationStatus.VERIFIED) {
            throw new IdentityVerificationException("Identity verification is not completed.");
        }
        if (record.getExpiresAt() != null && record.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IdentityVerificationException("Identity verification has expired.");
        }
    }
}
