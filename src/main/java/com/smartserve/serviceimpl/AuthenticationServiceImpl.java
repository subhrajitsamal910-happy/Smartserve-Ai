package com.smartserve.serviceimpl;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.dto.request.LoginRequest;
import com.smartserve.dto.response.AuthenticationResponse;
import com.smartserve.dto.response.AuthenticatedUserResponse;
import com.smartserve.entity.RefreshToken;
import com.smartserve.entity.User;
import com.smartserve.exception.LoginAttemptException;
import com.smartserve.repository.RefreshTokenRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.security.JwtService;
import com.smartserve.security.SmartServeUserDetails;
import com.smartserve.service.AuthenticationService;
import com.smartserve.util.SecureHashUtil;

@Service
public class AuthenticationServiceImpl implements AuthenticationService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int MAX_FAILED_LOGIN_ATTEMPTS = 6;
    private static final long LOGIN_FAILURE_WINDOW_SECONDS = 3600;
    private static final long ACCOUNT_LOCK_SECONDS = 3600;
    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final Clock clock;
    private static final long SESSION_TTL_SECONDS = 24 * 60 * 60;

    public AuthenticationServiceImpl(AuthenticationManager authenticationManager, UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository, JwtService jwtService, Clock clock) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    @Override
    @Transactional(noRollbackFor = LoginAttemptException.class)
    public AuthenticationResponse login(LoginRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        User account = userRepository.findByEmailForUpdate(email).orElse(null);
        LocalDateTime now = utcNow();
        if (account != null && account.getAccountLockedUntil() != null) {
            if (account.getAccountLockedUntil().isAfter(now)) {
                throw locked(account.getAccountLockedUntil(), now);
            }
            clearFailedLoginState(account, false);
        }

        if (account != null && account.getFailedLoginAttempts() != null
                && account.getFailedLoginAttempts() >= MAX_FAILED_LOGIN_ATTEMPTS) {
            account.setAccountLockedUntil(now.plusSeconds(ACCOUNT_LOCK_SECONDS));
            throw locked(account.getAccountLockedUntil(), now);
        }

        if (account != null && account.getFirstFailedAttemptAt() != null
                && account.getFirstFailedAttemptAt().plusSeconds(LOGIN_FAILURE_WINDOW_SECONDS).isBefore(now)) {
            clearFailedLoginState(account, false);
        }

        Authentication authenticated;
        try {
            authenticated = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword()));
        } catch (BadCredentialsException exception) {
            if (account == null) throw exception;
            recordFailedLogin(account, now);
            int failedAttempts = account.getFailedLoginAttempts();
            if (failedAttempts >= MAX_FAILED_LOGIN_ATTEMPTS) {
                account.setAccountLockedUntil(now.plusSeconds(ACCOUNT_LOCK_SECONDS));
                throw locked(account.getAccountLockedUntil(), now);
            }
            throw new LoginAttemptException("Invalid email or password.", org.springframework.http.HttpStatus.UNAUTHORIZED,
                    MAX_FAILED_LOGIN_ATTEMPTS - failedAttempts, false, 0, null);
        } catch (AuthenticationException exception) {
            throw exception;
        }

        if (account != null) clearFailedLoginState(account, true);
        SmartServeUserDetails principal = (SmartServeUserDetails) authenticated.getPrincipal();
        LocalDateTime loginTime = utcNow();
        return createSession(principal, loginTime, loginTime.plusSeconds(SESSION_TTL_SECONDS));
    }

    @Override
    @Transactional
    public AuthenticationResponse refresh(String rawRefreshToken) {
        String hash = SecureHashUtil.sha256(rawRefreshToken);
        LocalDateTime now = utcNow();
        RefreshToken oldToken = refreshTokenRepository.findByTokenForUpdate(hash)
                .filter(token -> !Boolean.TRUE.equals(token.getRevoked())
                        && sessionExpiry(token).isAfter(now))
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        oldToken.setRevoked(true);
        refreshTokenRepository.save(oldToken);
        User user = userRepository.findById(oldToken.getUser().getId())
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIsActive()))
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        LocalDateTime sessionCreatedAt = oldToken.getSessionCreatedAt() != null
                ? oldToken.getSessionCreatedAt() : oldToken.getCreatedAt();
        return createSession(details(user), sessionCreatedAt, sessionExpiry(oldToken));
    }

    @Override
    @Transactional
    public void logout(Authentication authentication) {
        SmartServeUserDetails principal = (SmartServeUserDetails) authentication.getPrincipal();
        if (principal.getSessionId() != null) {
            refreshTokenRepository.findById(principal.getSessionId()).ifPresent(token -> {
                token.setRevoked(true);
                refreshTokenRepository.save(token);
            });
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AuthenticatedUserResponse currentUser(Authentication authentication) {
        SmartServeUserDetails principal = (SmartServeUserDetails) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId()).orElseThrow();
        return userResponse(user);
    }

    private AuthenticationResponse createSession(SmartServeUserDetails userDetails,
            LocalDateTime sessionCreatedAt, LocalDateTime absoluteExpiry) {
        byte[] random = new byte[32];
        SECURE_RANDOM.nextBytes(random);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken(SecureHashUtil.sha256(rawToken));
        refreshToken.setUser(userRepository.getReferenceById(userDetails.getId()));
        refreshToken.setExpiryDate(absoluteExpiry);
        refreshToken.setSessionCreatedAt(sessionCreatedAt);
        refreshToken.setAbsoluteExpiryDate(absoluteExpiry);
        refreshToken.setRevoked(false);
        refreshToken = refreshTokenRepository.saveAndFlush(refreshToken);
        Instant sessionExpiryInstant = absoluteExpiry.toInstant(ZoneOffset.UTC);
        String accessToken = jwtService.createAccessToken(userDetails, refreshToken.getId(), sessionExpiryInstant);
        User user = userRepository.findById(userDetails.getId()).orElseThrow();
        long accessTtl = Math.max(0, Math.min(jwtService.getAccessTtlSeconds(),
                Duration.between(clock.instant(), sessionExpiryInstant).getSeconds()));
        return new AuthenticationResponse(accessToken, rawToken, "Bearer", accessTtl,
                sessionExpiryInstant, userResponse(user));
    }

    private SmartServeUserDetails details(User user) {
        return new SmartServeUserDetails(user.getId(), user.getEmail(), user.getPassword(),
                user.getRole().getName().name(), Boolean.TRUE.equals(user.getIsActive()), null);
    }

    private AuthenticatedUserResponse userResponse(User user) {
        return new AuthenticatedUserResponse(user.getId(), user.getFullName(), user.getEmail(),
                user.getPhoneNumber(), user.getRole().getName().name());
    }

    private LocalDateTime utcNow() { return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC); }

    private LocalDateTime sessionExpiry(RefreshToken token) {
        return token.getAbsoluteExpiryDate() != null ? token.getAbsoluteExpiryDate() : LocalDateTime.MIN;
    }

    private void recordFailedLogin(User account, LocalDateTime now) {
        LocalDateTime firstFailedAt = account.getFirstFailedAttemptAt();
        if (firstFailedAt == null || firstFailedAt.plusSeconds(LOGIN_FAILURE_WINDOW_SECONDS).isBefore(now)) {
            account.setFailedLoginAttempts(0);
            account.setFirstFailedAttemptAt(now);
        }
        account.setFailedLoginAttempts((account.getFailedLoginAttempts() == null ? 0 : account.getFailedLoginAttempts()) + 1);
        account.setLastFailedLoginAt(now);
    }

    private void clearFailedLoginState(User account, boolean clearAuditTimestamp) {
        account.setFailedLoginAttempts(0);
        account.setFirstFailedAttemptAt(null);
        account.setAccountLockedUntil(null);
        if (clearAuditTimestamp) account.setLastFailedLoginAt(null);
    }

    private LoginAttemptException locked(LocalDateTime lockedUntil, LocalDateTime now) {
        long remaining = Math.max(1, Duration.between(now, lockedUntil).getSeconds());
        return new LoginAttemptException(
                "Your account is temporarily locked due to multiple failed login attempts. Please try again after the lock expires.",
                org.springframework.http.HttpStatus.LOCKED, 0, true, remaining, lockedUntil);
    }
}
