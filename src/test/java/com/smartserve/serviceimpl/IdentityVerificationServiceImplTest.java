package com.smartserve.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.smartserve.entity.IdentityVerificationRecord;
import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.exception.IdentityVerificationException;
import com.smartserve.repository.IdentityVerificationRecordRepository;

@ExtendWith(MockitoExtension.class)
class IdentityVerificationServiceImplTest {
    @Mock private IdentityVerificationRecordRepository repository;

    @Test
    void rejectsIdentityReferenceExpiredAtTheCurrentInstant() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 19, 12, 0);
        IdentityVerificationRecord record = verifiedRecord(now);
        when(repository.findByVerificationReferenceAndEmail("reference", "i@example.com"))
                .thenReturn(Optional.of(record));
        var service = new IdentityVerificationServiceImpl(repository,
                Clock.fixed(now.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));

        assertThrows(IdentityVerificationException.class,
                () -> service.validateVerifiedIdentity("I@example.com", "reference"));
    }

    @Test
    void normalizesEmailIndependentOfDefaultLocaleAndAcceptsUnexpiredRecord() {
        Locale previous = Locale.getDefault();
        LocalDateTime now = LocalDateTime.of(2026, 12, 19, 12, 0);
        IdentityVerificationRecord record = verifiedRecord(now.plusSeconds(1));
        when(repository.findByVerificationReferenceAndEmail("reference", "i@example.com"))
                .thenReturn(Optional.of(record));
        var service = new IdentityVerificationServiceImpl(repository,
                Clock.fixed(now.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            service.validateVerifiedIdentity("I@example.com", "reference");
            verify(repository).findByVerificationReferenceAndEmail("reference", "i@example.com");
        } finally {
            Locale.setDefault(previous);
        }
        assertTrue(record.getExpiresAt().isAfter(now));
    }

    private IdentityVerificationRecord verifiedRecord(LocalDateTime expiresAt) {
        IdentityVerificationRecord record = new IdentityVerificationRecord();
        record.setStatus(IdentityVerificationStatus.VERIFIED);
        record.setExpiresAt(expiresAt);
        return record;
    }
}
