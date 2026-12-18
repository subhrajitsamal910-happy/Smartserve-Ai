package com.smartserve.serviceimpl;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.smartserve.entity.IdentityVerificationRecord;
import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.exception.IdentityVerificationException;
import com.smartserve.repository.IdentityVerificationRecordRepository;
import com.smartserve.service.IdentityVerificationService;

@Service
public class IdentityVerificationServiceImpl implements IdentityVerificationService {
    private final IdentityVerificationRecordRepository repository;
    private final Clock clock;

    public IdentityVerificationServiceImpl(IdentityVerificationRecordRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public void validateVerifiedIdentity(String email, String verificationReference) {
        if (verificationReference == null || verificationReference.isBlank()) {
            throw new IdentityVerificationException("Aadhaar identity verification is required.");
        }
        IdentityVerificationRecord record = repository
                .findByVerificationReferenceAndEmail(verificationReference, email.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new IdentityVerificationException("Identity verification reference is invalid."));
        if (record.getStatus() != IdentityVerificationStatus.VERIFIED) {
            throw new IdentityVerificationException("Identity verification is not completed.");
        }
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        if (record.getExpiresAt() != null && !record.getExpiresAt().isAfter(now)) {
            throw new IdentityVerificationException("Identity verification has expired.");
        }
    }
}
