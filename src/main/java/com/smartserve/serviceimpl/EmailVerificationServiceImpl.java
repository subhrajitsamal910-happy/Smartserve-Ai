package com.smartserve.serviceimpl;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.entity.EmailVerificationRecord;
import com.smartserve.exception.EmailNotVerifiedException;
import com.smartserve.exception.InvalidRegistrationTokenException;
import com.smartserve.exception.ExpiredRegistrationTokenException;
import com.smartserve.repository.EmailVerificationRecordRepository;
import com.smartserve.service.EmailVerificationService;
import com.smartserve.util.SecureHashUtil;

@Service
public class EmailVerificationServiceImpl implements EmailVerificationService {
    private final EmailVerificationRecordRepository repository;

    public EmailVerificationServiceImpl(EmailVerificationRecordRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void consumeVerifiedToken(String email, String token) {
        if (email == null || token == null || token.isBlank()) throw new EmailNotVerifiedException();
        EmailVerificationRecord record = repository
                .findByTokenHashAndEmailForUpdate(SecureHashUtil.sha256(token), email.trim().toLowerCase())
                .orElseThrow(InvalidRegistrationTokenException::new);
        if (Boolean.TRUE.equals(record.getRevoked()) || record.getConsumedAt() != null) {
            throw new EmailNotVerifiedException();
        }
        if (!record.getExpiresAt().isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            throw new ExpiredRegistrationTokenException();
        }
        record.setConsumedAt(LocalDateTime.now(ZoneOffset.UTC));
        repository.save(record);
    }
}
