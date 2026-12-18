package com.smartserve.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import com.smartserve.dto.request.LoginRequest;
import com.smartserve.entity.RefreshToken;
import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.repository.RefreshTokenRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.security.JwtService;
import com.smartserve.security.SmartServeUserDetails;

@ExtendWith(MockitoExtension.class)
class AuthenticationSessionServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock private AuthenticationManager authenticationManager;
    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    private AuthenticationServiceImpl service;
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService("test-only-signing-key-with-at-least-32-bytes", "test-issuer", 900, CLOCK);
        service = new AuthenticationServiceImpl(authenticationManager, userRepository, refreshTokenRepository,
                jwtService, CLOCK);
    }

    @Test
    void successfulLoginCreatesSessionWithExactlyTwentyFourHourDeadline() {
        SmartServeUserDetails principal = details();
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user()));
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(userRepository.getReferenceById(17L)).thenReturn(user());
        when(refreshTokenRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            RefreshToken token = invocation.getArgument(0);
            token.setId(41L);
            return token;
        });
        when(userRepository.findById(17L)).thenReturn(Optional.of(user()));

        LoginRequest request = new LoginRequest();
        request.setEmail("user@example.com");
        request.setPassword("Password@123");
        var response = service.login(request);

        assertEquals(NOW.plusSeconds(86400), response.sessionExpiresAt());
        assertEquals(NOW.plusSeconds(900).toEpochMilli(),
                jwtService.parse(response.accessToken()).getExpiration().toInstant().toEpochMilli());
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).saveAndFlush(saved.capture());
        assertEquals(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC), saved.getValue().getSessionCreatedAt());
        assertEquals(LocalDateTime.ofInstant(NOW.plusSeconds(86400), ZoneOffset.UTC), saved.getValue().getExpiryDate());
        assertEquals(LocalDateTime.ofInstant(NOW.plusSeconds(86400), ZoneOffset.UTC), saved.getValue().getAbsoluteExpiryDate());
    }

    @Test
    void refreshRotationPreservesOriginalAbsoluteDeadline() {
        RefreshToken oldToken = sessionToken(41L, NOW.minusSeconds(3600), NOW.plusSeconds(23 * 3600L));
        when(refreshTokenRepository.findByTokenForUpdate(anyString())).thenReturn(Optional.of(oldToken));
        when(userRepository.findById(17L)).thenReturn(Optional.of(user()));
        when(userRepository.getReferenceById(17L)).thenReturn(user());
        when(refreshTokenRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            RefreshToken token = invocation.getArgument(0);
            token.setId(42L);
            return token;
        });

        var response = service.refresh("opaque-old-token");

        assertEquals(NOW.plusSeconds(23 * 3600L), response.sessionExpiresAt());
        assertEquals(true, oldToken.getRevoked());
        ArgumentCaptor<RefreshToken> rotated = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).saveAndFlush(rotated.capture());
        assertEquals(oldToken.getSessionCreatedAt(), rotated.getValue().getSessionCreatedAt());
        assertEquals(oldToken.getAbsoluteExpiryDate(), rotated.getValue().getAbsoluteExpiryDate());
        assertEquals(oldToken.getAbsoluteExpiryDate(), rotated.getValue().getExpiryDate());
    }

    @Test
    void refreshRejectsSessionAfterAbsoluteDeadline() {
        RefreshToken expired = sessionToken(41L, NOW.minusSeconds(86401), NOW.minusSeconds(1));
        when(refreshTokenRepository.findByTokenForUpdate(anyString())).thenReturn(Optional.of(expired));

        assertThrows(BadCredentialsException.class, () -> service.refresh("expired-token"));
        verify(refreshTokenRepository, never()).saveAndFlush(any());
        verify(userRepository, never()).findById(any());
    }

    @Test
    void refreshRejectsLegacySessionWithoutAbsoluteDeadline() {
        RefreshToken legacy = sessionToken(41L, NOW.minusSeconds(60), NOW.plusSeconds(3600));
        legacy.setAbsoluteExpiryDate(null);
        when(refreshTokenRepository.findByTokenForUpdate(anyString())).thenReturn(Optional.of(legacy));

        assertThrows(BadCredentialsException.class, () -> service.refresh("legacy-token"));
        verify(refreshTokenRepository, never()).saveAndFlush(any());
    }

    private RefreshToken sessionToken(Long id, Instant createdAt, Instant expiresAt) {
        RefreshToken token = new RefreshToken();
        token.setId(id);
        token.setToken("stored-hash");
        token.setUser(user());
        token.setRevoked(false);
        token.setCreatedAt(LocalDateTime.ofInstant(createdAt, ZoneOffset.UTC));
        token.setExpiryDate(LocalDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
        token.setSessionCreatedAt(LocalDateTime.ofInstant(createdAt, ZoneOffset.UTC));
        token.setAbsoluteExpiryDate(LocalDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
        return token;
    }

    private SmartServeUserDetails details() {
        return new SmartServeUserDetails(17L, "user@example.com", "bcrypt-hash", "USER", true, null);
    }

    private User user() {
        Role role = new Role();
        role.setName(RoleName.USER);
        User user = new User();
        user.setId(17L);
        user.setFullName("Test User");
        user.setEmail("user@example.com");
        user.setPassword("bcrypt-hash");
        user.setPhoneNumber("1234567890");
        user.setIsActive(true);
        user.setRole(role);
        return user;
    }
}
