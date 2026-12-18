package com.smartserve.serviceimpl;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.entity.EmailVerificationRecord;
import com.smartserve.exception.InvalidRegistrationTokenException;
import com.smartserve.exception.OtpRateLimitException;
import com.smartserve.repository.EmailVerificationRecordRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.RegistrationOtpEmailService;
import com.smartserve.service.RegistrationOtpService;
import com.smartserve.util.SecureHashUtil;

@Service
public class RegistrationOtpServiceImpl implements RegistrationOtpService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final EmailVerificationRecordRepository verificationRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RegistrationOtpEmailService emailService;
    private final int otpTtlSeconds;
    private final int cooldownSeconds;
    private final int maxAttempts;
    private final int maxSends;
    private final int sendWindowSeconds;

    public RegistrationOtpServiceImpl(EmailVerificationRecordRepository verificationRepository,
            UserRepository userRepository, PasswordEncoder passwordEncoder,
            RegistrationOtpEmailService emailService,
            @Value("${smartserve.registration.otp-ttl-seconds:300}") int otpTtlSeconds,
            @Value("${smartserve.registration.otp-cooldown-seconds:60}") int cooldownSeconds,
            @Value("${smartserve.registration.otp-max-attempts:5}") int maxAttempts,
            @Value("${smartserve.registration.otp-max-sends:5}") int maxSends,
            @Value("${smartserve.registration.otp-send-window-seconds:3600}") int sendWindowSeconds) {
        this.verificationRepository = verificationRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.otpTtlSeconds = otpTtlSeconds;
        this.cooldownSeconds = cooldownSeconds;
        this.maxAttempts = maxAttempts;
        this.maxSends = maxSends;
        this.sendWindowSeconds = sendWindowSeconds;
    }

    @Override
    @Transactional
    public void send(String rawEmail, boolean resend) {
        String email = normalize(rawEmail);
        LocalDateTime now = utcNow();
        var latest = verificationRepository.findTopByEmailOrderByCreatedAtDesc(email);
        if (latest.isEmpty() && resend) return;
        if (latest.isPresent()) {
            EmailVerificationRecord previous = latest.get();
            if (resend && (previous.getLastSentAt() == null || previous.getConsumedAt() != null)) return;
            if (previous.getLastSentAt() != null
                    && previous.getLastSentAt().plusSeconds(cooldownSeconds).isAfter(now)) {
                throw new OtpRateLimitException("Please wait before requesting another verification code.");
            }
            if (resend && previous.getConsumedAt() != null) {
                throw new IllegalArgumentException("No active verification request was found.");
            }
        }
        if (verificationRepository.countByEmailAndLastSentAtAfter(email,
                now.minusSeconds(sendWindowSeconds)) >= maxSends) {
            throw new OtpRateLimitException("Verification request limit reached. Try again later.");
        }

        // Keep duplicate-account responses indistinguishable from normal OTP requests.
        if (userRepository.existsByEmail(email)) return;

        verificationRepository.findAllByEmailAndConsumedAtIsNull(email).forEach(record -> record.setRevoked(true));
        String otp = String.format(java.util.Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        EmailVerificationRecord record = new EmailVerificationRecord();
        record.setEmail(email);
        record.setTokenHash(passwordEncoder.encode(otp));
        record.setExpiresAt(now.plusSeconds(otpTtlSeconds));
        record.setLastSentAt(now);
        record.setAttempts(0);
        record.setRevoked(false);
        verificationRepository.save(record);
        emailService.sendRegistrationOtp(email, otp);
    }

    @Override
    @Transactional(noRollbackFor = InvalidRegistrationTokenException.class)
    public String verify(String rawEmail, String otp) {
        String email = normalize(rawEmail);
        EmailVerificationRecord record = verificationRepository.findTopByEmailOrderByCreatedAtDesc(email)
                .orElseThrow(InvalidRegistrationTokenException::new);
        LocalDateTime now = utcNow();
        if (Boolean.TRUE.equals(record.getRevoked()) || record.getConsumedAt() != null
                || record.getExpiresAt() == null || !record.getExpiresAt().isAfter(now)
                || record.getAttempts() >= maxAttempts) {
            throw new InvalidRegistrationTokenException();
        }
        if (!passwordEncoder.matches(otp, record.getTokenHash())) {
            record.setAttempts(record.getAttempts() + 1);
            if (record.getAttempts() >= maxAttempts) record.setRevoked(true);
            throw new InvalidRegistrationTokenException();
        }
        record.setConsumedAt(now);
        record.setRevoked(true);
        String registrationToken = UUID.randomUUID().toString() + UUID.randomUUID();
        EmailVerificationRecord proof = new EmailVerificationRecord();
        proof.setEmail(email);
        proof.setTokenHash(SecureHashUtil.sha256(registrationToken));
        proof.setExpiresAt(now.plusMinutes(10));
        proof.setConsumedAt(null);
        proof.setRevoked(false);
        proof.setAttempts(0);
        proof.setLastSentAt(null);
        verificationRepository.save(proof);
        return registrationToken;
    }

    private String normalize(String email) {
        if (email == null || email.isBlank()) throw new IllegalArgumentException("A valid email address is required.");
        return email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
