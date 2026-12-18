package com.smartserve.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.smartserve.entity.EmailVerificationRecord;
import com.smartserve.exception.InvalidRegistrationTokenException;
import com.smartserve.exception.OtpRateLimitException;
import com.smartserve.repository.EmailVerificationRecordRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.RegistrationOtpEmailService;

@ExtendWith(MockitoExtension.class)
class RegistrationOtpServiceImplTest {
    @Mock private EmailVerificationRecordRepository verificationRepository;
    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RegistrationOtpEmailService emailService;
    private RegistrationOtpServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RegistrationOtpServiceImpl(verificationRepository, userRepository, passwordEncoder,
                emailService, 300, 60, 5, 5, 3600);
    }

    @Test
    void sendStoresOnlyHashedOtpAndSendsItWithoutCreatingUser() {
        when(verificationRepository.findTopByEmailOrderByCreatedAtDesc("new@example.com"))
                .thenReturn(Optional.empty());
        when(verificationRepository.countByEmailAndLastSentAtAfter(anyString(), any())).thenReturn(0L);
        when(verificationRepository.findAllByEmailAndConsumedAtIsNull(anyString())).thenReturn(List.of());
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("bcrypt-hash");

        service.send("New@Example.com", false);

        ArgumentCaptor<EmailVerificationRecord> saved = ArgumentCaptor.forClass(EmailVerificationRecord.class);
        verify(verificationRepository).save(saved.capture());
        verify(emailService).sendRegistrationOtp(org.mockito.ArgumentMatchers.eq("new@example.com"), anyString());
        verify(userRepository, never()).save(any());
        org.junit.jupiter.api.Assertions.assertEquals("bcrypt-hash", saved.getValue().getTokenHash());
        org.junit.jupiter.api.Assertions.assertEquals(0, saved.getValue().getAttempts());
    }

    @Test
    void verifyConsumesOtpAndReturnsRegistrationProof() {
        EmailVerificationRecord otpRecord = activeRecord("otp-bcrypt");
        when(verificationRepository.findTopByEmailOrderByCreatedAtDesc("new@example.com"))
                .thenReturn(Optional.of(otpRecord));
        when(passwordEncoder.matches("123456", "otp-bcrypt")).thenReturn(true);
        when(verificationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        String registrationToken = service.verify("new@example.com", "123456");

        assertNotNull(registrationToken);
        org.junit.jupiter.api.Assertions.assertNotEquals("123456", registrationToken);
        org.junit.jupiter.api.Assertions.assertNotNull(otpRecord.getConsumedAt());
        org.junit.jupiter.api.Assertions.assertTrue(otpRecord.getRevoked());
        verify(verificationRepository).save(any());
    }

    @Test
    void incorrectOtpIncrementsAttemptCountAndDoesNotIssueRegistrationToken() {
        EmailVerificationRecord otpRecord = activeRecord("otp-bcrypt");
        when(verificationRepository.findTopByEmailOrderByCreatedAtDesc("new@example.com"))
                .thenReturn(Optional.of(otpRecord));
        when(passwordEncoder.matches("000000", "otp-bcrypt")).thenReturn(false);

        assertThrows(InvalidRegistrationTokenException.class, () -> service.verify("new@example.com", "000000"));

        org.junit.jupiter.api.Assertions.assertEquals(1, otpRecord.getAttempts());
        verify(verificationRepository, never()).save(any());
    }

    @Test
    void expiredOtpIsRejected() {
        EmailVerificationRecord expired = activeRecord("otp-bcrypt");
        expired.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        when(verificationRepository.findTopByEmailOrderByCreatedAtDesc("new@example.com"))
                .thenReturn(Optional.of(expired));

        assertThrows(InvalidRegistrationTokenException.class, () -> service.verify("new@example.com", "123456"));
    }

    @Test
    void resendCooldownIsEnforced() {
        EmailVerificationRecord active = activeRecord("otp-bcrypt");
        active.setLastSentAt(LocalDateTime.now(ZoneOffset.UTC));
        when(verificationRepository.findTopByEmailOrderByCreatedAtDesc("new@example.com"))
                .thenReturn(Optional.of(active));

        assertThrows(OtpRateLimitException.class, () -> service.send("new@example.com", true));
        verify(emailService, never()).sendRegistrationOtp(anyString(), anyString());
    }

    private EmailVerificationRecord activeRecord(String hash) {
        EmailVerificationRecord record = new EmailVerificationRecord();
        record.setEmail("new@example.com");
        record.setTokenHash(hash);
        record.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5));
        record.setRevoked(false);
        record.setAttempts(0);
        return record;
    }
}
