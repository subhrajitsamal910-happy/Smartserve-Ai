package com.smartserve.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.smartserve.dto.request.ResetPasswordRequest;
import com.smartserve.entity.PasswordResetRecord;
import com.smartserve.entity.User;
import com.smartserve.exception.InvalidPasswordResetTokenException;
import com.smartserve.exception.InvalidPasswordException;
import com.smartserve.repository.PasswordResetRecordRepository;
import com.smartserve.repository.RefreshTokenRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.RegistrationOtpEmailService;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceImplTest {
    private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");

    @Mock private UserRepository userRepository;
    @Mock private PasswordResetRecordRepository resetRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RegistrationOtpEmailService emailService;
    private PasswordResetServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PasswordResetServiceImpl(userRepository, resetRepository, refreshTokenRepository,
                passwordEncoder, emailService, Clock.fixed(NOW, ZoneOffset.UTC), 300, 60, 5, 5, 3600, 600);
    }

    @Test
    void requestsHashedOtpAndReturnsSameGenericBehaviorForUnknownEmail() {
        User user = user();
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(resetRepository.findTopByUserIdOrderByCreatedAtDesc(17L)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("bcrypt-otp-hash");

        service.requestOtp("User@Example.com");

        ArgumentCaptor<PasswordResetRecord> saved = ArgumentCaptor.forClass(PasswordResetRecord.class);
        verify(resetRepository).save(saved.capture());
        assertEquals("bcrypt-otp-hash", saved.getValue().getOtpHash());
        assertEquals(0, saved.getValue().getAttempts());
        verify(emailService).sendPasswordResetOtp(eq("user@example.com"), anyString());

        when(userRepository.findByEmailForUpdate("unknown@example.com")).thenReturn(Optional.empty());
        service.requestOtp("unknown@example.com");
        verify(emailService, never()).sendPasswordResetOtp(eq("unknown@example.com"), anyString());
    }

    @Test
    void validOtpIsConsumedAndReturnsOpaqueResetGrant() {
        User user = user();
        PasswordResetRecord record = activeRecord(user);
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(resetRepository.findTopByUserIdOrderByCreatedAtDesc(17L)).thenReturn(Optional.of(record));
        when(passwordEncoder.matches("123456", "otp-hash")).thenReturn(true);
        when(resetRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        String token = service.verifyOtp("user@example.com", "123456");

        assertNotNull(token);
        assertNotEquals("123456", token);
        assertNotNull(record.getOtpUsedAt());
        assertNotNull(record.getVerifiedAt());
        assertNotNull(record.getResetTokenHash());
        assertNotEquals(token, record.getResetTokenHash());
    }

    @Test
    void incorrectOtpIncrementsAttemptsAndDoesNotIssueGrant() {
        User user = user();
        PasswordResetRecord record = activeRecord(user);
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(resetRepository.findTopByUserIdOrderByCreatedAtDesc(17L)).thenReturn(Optional.of(record));
        when(passwordEncoder.matches("000000", "otp-hash")).thenReturn(false);

        assertThrows(InvalidPasswordResetTokenException.class, () -> service.verifyOtp("user@example.com", "000000"));
        assertEquals(1, record.getAttempts());
        verify(resetRepository).save(record);
    }

    @Test
    void expiredOtpAndOtpReplayAreRejected() {
        User user = user();
        PasswordResetRecord expired = activeRecord(user);
        expired.setExpiresAt(java.time.LocalDateTime.ofInstant(NOW.minusSeconds(1), ZoneOffset.UTC));
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(resetRepository.findTopByUserIdOrderByCreatedAtDesc(17L)).thenReturn(Optional.of(expired));
        assertThrows(InvalidPasswordResetTokenException.class, () -> service.verifyOtp("user@example.com", "123456"));

        expired.setExpiresAt(java.time.LocalDateTime.ofInstant(NOW.plusSeconds(60), ZoneOffset.UTC));
        expired.setOtpUsedAt(java.time.LocalDateTime.ofInstant(NOW.minusSeconds(1), ZoneOffset.UTC));
        assertThrows(InvalidPasswordResetTokenException.class, () -> service.verifyOtp("user@example.com", "123456"));
    }

    @Test
    void successfulResetEncodesPasswordConsumesGrantAndRevokesSessions() {
        User user = user();
        PasswordResetRecord record = activeRecord(user);
        record.setVerifiedAt(java.time.LocalDateTime.ofInstant(NOW.minusSeconds(10), ZoneOffset.UTC));
        record.setOtpUsedAt(java.time.LocalDateTime.ofInstant(NOW.minusSeconds(10), ZoneOffset.UTC));
        record.setResetTokenHash(com.smartserve.util.SecureHashUtil.sha256("one-time-token"));
        record.setResetTokenExpiresAt(java.time.LocalDateTime.ofInstant(NOW.plusSeconds(300), ZoneOffset.UTC));
        when(resetRepository.findByResetTokenHashForUpdate(anyString())).thenReturn(Optional.of(record));
        when(userRepository.findById(17L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("NewPassword@123")).thenReturn("new-bcrypt-hash");

        service.resetPassword(request("one-time-token", "NewPassword@123", "NewPassword@123"));

        assertEquals("new-bcrypt-hash", user.getPassword());
        assertNotNull(record.getResetTokenUsedAt());
        org.junit.jupiter.api.Assertions.assertTrue(record.getRevoked());
        verify(refreshTokenRepository).revokeAllByUserId(17L);
    }

    @Test
    void passwordMismatchAndReusedResetGrantAreRejected() {
        User user = user();
        PasswordResetRecord record = activeRecord(user);
        record.setVerifiedAt(java.time.LocalDateTime.ofInstant(NOW.minusSeconds(10), ZoneOffset.UTC));
        record.setOtpUsedAt(java.time.LocalDateTime.ofInstant(NOW.minusSeconds(10), ZoneOffset.UTC));
        record.setResetTokenHash(com.smartserve.util.SecureHashUtil.sha256("one-time-token"));
        record.setResetTokenExpiresAt(java.time.LocalDateTime.ofInstant(NOW.plusSeconds(300), ZoneOffset.UTC));
        when(resetRepository.findByResetTokenHashForUpdate(anyString())).thenReturn(Optional.of(record));

        assertThrows(InvalidPasswordException.class, () -> service.resetPassword(
                request("one-time-token", "NewPassword@123", "OtherPassword@123")));
        record.setResetTokenUsedAt(java.time.LocalDateTime.ofInstant(NOW.minusSeconds(1), ZoneOffset.UTC));
        assertThrows(InvalidPasswordResetTokenException.class, () -> service.resetPassword(
                request("one-time-token", "NewPassword@123", "NewPassword@123")));
        verify(refreshTokenRepository, never()).revokeAllByUserId(any());
    }

    private User user() {
        User user = new User();
        user.setId(17L);
        user.setEmail("user@example.com");
        user.setPassword("old-password-hash");
        user.setIsActive(true);
        return user;
    }

    private PasswordResetRecord activeRecord(User user) {
        PasswordResetRecord record = new PasswordResetRecord();
        record.setUser(user);
        record.setEmail(user.getEmail());
        record.setOtpHash("otp-hash");
        record.setExpiresAt(java.time.LocalDateTime.ofInstant(NOW.plusSeconds(300), ZoneOffset.UTC));
        record.setAttempts(0);
        record.setRevoked(false);
        return record;
    }

    private ResetPasswordRequest request(String token, String password, String confirmation) {
        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setResetToken(token);
        request.setNewPassword(password);
        request.setConfirmPassword(confirmation);
        return request;
    }
}
