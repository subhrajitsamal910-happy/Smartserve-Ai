package com.smartserve.serviceimpl;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.dto.request.ResetPasswordRequest;
import com.smartserve.entity.PasswordResetRecord;
import com.smartserve.exception.InvalidPasswordResetTokenException;
import com.smartserve.repository.PasswordResetRecordRepository;
import com.smartserve.repository.RefreshTokenRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.PasswordResetService;
import com.smartserve.service.RegistrationOtpEmailService;
import com.smartserve.util.PasswordPolicy;
import com.smartserve.util.SecureHashUtil;

@Service
public class PasswordResetServiceImpl implements PasswordResetService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String GENERIC_MESSAGE = "If the address is eligible, a password reset code will be sent.";

    private final UserRepository userRepository;
    private final PasswordResetRecordRepository resetRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final RegistrationOtpEmailService emailService;
    private final Clock clock;
    private final int otpTtlSeconds;
    private final int cooldownSeconds;
    private final int maxAttempts;
    private final int maxSends;
    private final int sendWindowSeconds;
    private final int resetTokenTtlSeconds;

    public PasswordResetServiceImpl(UserRepository userRepository, PasswordResetRecordRepository resetRepository,
            RefreshTokenRepository refreshTokenRepository, PasswordEncoder passwordEncoder,
            RegistrationOtpEmailService emailService, Clock clock,
            @Value("${smartserve.password-reset.otp-ttl-seconds:300}") int otpTtlSeconds,
            @Value("${smartserve.password-reset.otp-cooldown-seconds:60}") int cooldownSeconds,
            @Value("${smartserve.password-reset.otp-max-attempts:5}") int maxAttempts,
            @Value("${smartserve.password-reset.otp-max-sends:5}") int maxSends,
            @Value("${smartserve.password-reset.otp-send-window-seconds:3600}") int sendWindowSeconds,
            @Value("${smartserve.password-reset.token-ttl-seconds:600}") int resetTokenTtlSeconds) {
        this.userRepository = userRepository;
        this.resetRepository = resetRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.clock = clock;
        this.otpTtlSeconds = otpTtlSeconds;
        this.cooldownSeconds = cooldownSeconds;
        this.maxAttempts = maxAttempts;
        this.maxSends = maxSends;
        this.sendWindowSeconds = sendWindowSeconds;
        this.resetTokenTtlSeconds = resetTokenTtlSeconds;
    }

    @Override
    @Transactional
    public void requestOtp(String rawEmail) {
        String email = normalize(rawEmail);
        var user = userRepository.findByEmailForUpdate(email);
        if (user.isEmpty() || !Boolean.TRUE.equals(user.get().getIsActive())) return;

        LocalDateTime now = utcNow();
        var latest = resetRepository.findTopByUserIdOrderByCreatedAtDesc(user.get().getId());
        if (latest.isPresent()) {
            PasswordResetRecord previous = latest.get();
            if (previous.getLastSentAt().plusSeconds(cooldownSeconds).isAfter(now)) return;
            if (previous.getSendWindowStartedAt().plusSeconds(sendWindowSeconds).isAfter(now)
                    && previous.getSendsInWindow() >= maxSends) return;
            if (!previous.getSendWindowStartedAt().plusSeconds(sendWindowSeconds).isAfter(now)) {
                previous.setSendWindowStartedAt(now);
                previous.setSendsInWindow(0);
            }
            previous.setRevoked(true);
            resetRepository.save(previous);
        }

        String otp = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        PasswordResetRecord record = new PasswordResetRecord();
        record.setUser(user.get());
        record.setEmail(email);
        record.setOtpHash(passwordEncoder.encode(otp));
        record.setExpiresAt(now.plusSeconds(otpTtlSeconds));
        record.setAttempts(0);
        record.setSendWindowStartedAt(latest.filter(previous -> previous.getSendWindowStartedAt()
                .plusSeconds(sendWindowSeconds).isAfter(now)).map(PasswordResetRecord::getSendWindowStartedAt).orElse(now));
        record.setSendsInWindow(latest.filter(previous -> previous.getSendWindowStartedAt()
                .plusSeconds(sendWindowSeconds).isAfter(now)).map(previous -> previous.getSendsInWindow() + 1).orElse(1));
        record.setLastSentAt(now);
        record.setRevoked(false);
        resetRepository.save(record);
        emailService.sendPasswordResetOtp(email, otp);
    }

    @Override
    @Transactional(noRollbackFor = InvalidPasswordResetTokenException.class)
    public String verifyOtp(String rawEmail, String otp) {
        String email = normalize(rawEmail);
        PasswordResetRecord record = userRepository.findByEmailForUpdate(email)
                .flatMap(user -> resetRepository.findTopByUserIdOrderByCreatedAtDesc(user.getId()))
                .orElseThrow(InvalidPasswordResetTokenException::new);
        LocalDateTime now = utcNow();
        if (Boolean.TRUE.equals(record.getRevoked()) || record.getOtpUsedAt() != null
                || record.getExpiresAt() == null || !record.getExpiresAt().isAfter(now)
                || record.getAttempts() >= maxAttempts) {
            throw new InvalidPasswordResetTokenException();
        }
        if (!passwordEncoder.matches(otp, record.getOtpHash())) {
            record.setAttempts(record.getAttempts() + 1);
            resetRepository.save(record);
            throw new InvalidPasswordResetTokenException();
        }

        String resetToken = randomToken();
        record.setVerifiedAt(now);
        record.setOtpUsedAt(now);
        record.setResetTokenHash(SecureHashUtil.sha256(resetToken));
        record.setResetTokenExpiresAt(now.plusSeconds(resetTokenTtlSeconds));
        resetRepository.save(record);
        return resetToken;
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetRecord record = resetRepository.findByResetTokenHashForUpdate(
                SecureHashUtil.sha256(request.getResetToken()))
                .orElseThrow(InvalidPasswordResetTokenException::new);
        LocalDateTime now = utcNow();
        if (Boolean.TRUE.equals(record.getRevoked()) || record.getVerifiedAt() == null
                || record.getOtpUsedAt() == null || record.getResetTokenUsedAt() != null
                || record.getResetTokenExpiresAt() == null || !record.getResetTokenExpiresAt().isAfter(now)) {
            throw new InvalidPasswordResetTokenException();
        }
        PasswordPolicy.validate(request.getNewPassword(), request.getConfirmPassword());
        var user = userRepository.findById(record.getUser().getId())
                .orElseThrow(InvalidPasswordResetTokenException::new);
        if (!Boolean.TRUE.equals(user.getIsActive())) throw new InvalidPasswordResetTokenException();

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        record.setResetTokenUsedAt(now);
        record.setRevoked(true);
        refreshTokenRepository.revokeAllByUserId(user.getId());
    }

    private String normalize(String email) {
        if (email == null || email.isBlank()) throw new IllegalArgumentException("A valid email address is required.");
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
