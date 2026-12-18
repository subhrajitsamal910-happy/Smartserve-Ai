package com.smartserve.serviceimpl;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.dto.request.LoginRequest;
import com.smartserve.dto.response.AuthenticationResponse;
import com.smartserve.dto.response.AuthenticatedUserResponse;
import com.smartserve.entity.RefreshToken;
import com.smartserve.entity.User;
import com.smartserve.repository.RefreshTokenRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.security.JwtService;
import com.smartserve.security.SmartServeUserDetails;
import com.smartserve.service.AuthenticationService;
import com.smartserve.util.SecureHashUtil;

@Service
public class AuthenticationServiceImpl implements AuthenticationService {
    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final long refreshTtlSeconds;

    public AuthenticationServiceImpl(AuthenticationManager authenticationManager, UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository, JwtService jwtService,
            @Value("${smartserve.jwt.refresh-ttl-seconds:604800}") long refreshTtlSeconds) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.refreshTtlSeconds = refreshTtlSeconds;
    }

    @Override
    public AuthenticationResponse login(LoginRequest request) {
        String email = request.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
        Authentication authenticated = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.getPassword()));
        SmartServeUserDetails principal = (SmartServeUserDetails) authenticated.getPrincipal();
        return createSession(principal);
    }

    @Override
    @Transactional
    public AuthenticationResponse refresh(String rawRefreshToken) {
        String hash = SecureHashUtil.sha256(rawRefreshToken);
        RefreshToken oldToken = refreshTokenRepository.findByTokenForUpdate(hash)
                .filter(token -> !Boolean.TRUE.equals(token.getRevoked())
                        && token.getExpiryDate().isAfter(utcNow()))
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        oldToken.setRevoked(true);
        refreshTokenRepository.save(oldToken);
        User user = userRepository.findById(oldToken.getUser().getId())
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIsActive()))
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
        return createSession(details(user));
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

    private AuthenticationResponse createSession(SmartServeUserDetails userDetails) {
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(
                (UUID.randomUUID().toString() + UUID.randomUUID()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken(SecureHashUtil.sha256(rawToken));
        refreshToken.setUser(userRepository.getReferenceById(userDetails.getId()));
        refreshToken.setExpiryDate(utcNow().plusSeconds(refreshTtlSeconds));
        refreshToken.setRevoked(false);
        refreshToken = refreshTokenRepository.saveAndFlush(refreshToken);
        String accessToken = jwtService.createAccessToken(userDetails, refreshToken.getId());
        User user = userRepository.findById(userDetails.getId()).orElseThrow();
        return new AuthenticationResponse(accessToken, rawToken, "Bearer", jwtService.getAccessTtlSeconds(),
                userResponse(user));
    }

    private SmartServeUserDetails details(User user) {
        return new SmartServeUserDetails(user.getId(), user.getEmail(), user.getPassword(),
                user.getRole().getName().name(), Boolean.TRUE.equals(user.getIsActive()), null);
    }

    private AuthenticatedUserResponse userResponse(User user) {
        return new AuthenticatedUserResponse(user.getId(), user.getFullName(), user.getEmail(),
                user.getPhoneNumber(), user.getRole().getName().name());
    }

    private LocalDateTime utcNow() { return LocalDateTime.now(ZoneOffset.UTC); }
}
