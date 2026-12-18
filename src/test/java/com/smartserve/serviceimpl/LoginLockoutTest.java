package com.smartserve.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
import com.smartserve.exception.LoginAttemptException;
import com.smartserve.repository.RefreshTokenRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.security.JwtService;
import com.smartserve.security.SmartServeUserDetails;

@ExtendWith(MockitoExtension.class)
class LoginLockoutTest {
    private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");
    private static final LocalDateTime NOW_LOCAL = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock private AuthenticationManager authenticationManager;
    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    private AuthenticationServiceImpl service;
    private User account;

    @BeforeEach
    void setUp() {
        JwtService jwtService = new JwtService("test-only-signing-key-with-at-least-32-bytes", "test-issuer", 900, CLOCK);
        service = new AuthenticationServiceImpl(authenticationManager, userRepository, refreshTokenRepository,
                jwtService, CLOCK);
        account = user();
        when(userRepository.findByEmailForUpdate("lock@example.com")).thenReturn(Optional.of(account));
    }

    @Test
    void firstFiveFailuresReturn401WithDecrementingAttemptsAndSixthLocksForOneHour() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("bad credentials"));

        for (int attempt = 1; attempt <= 5; attempt++) {
            LoginAttemptException response = assertThrows(LoginAttemptException.class, () -> service.login(request("wrong")));
            assertEquals(401, response.getStatus().value());
            assertEquals(6 - attempt, response.getRemainingAttempts());
            assertEquals(attempt, account.getFailedLoginAttempts());
        }

        LoginAttemptException locked = assertThrows(LoginAttemptException.class, () -> service.login(request("wrong")));
        assertEquals(423, locked.getStatus().value());
        assertEquals(0, locked.getRemainingAttempts());
        assertEquals(3600, locked.getRemainingLockTime());
        assertEquals(NOW_LOCAL.plusHours(1), locked.getLockedUntil());
        assertEquals(6, account.getFailedLoginAttempts());
        assertEquals(NOW_LOCAL.plusHours(1), account.getAccountLockedUntil());

        assertThrows(LoginAttemptException.class, () -> service.login(request("correct")));
        assertThrows(LoginAttemptException.class, () -> service.login(request("wrong-again")));
        verify(authenticationManager, times(6)).authenticate(any(Authentication.class));
        assertEquals(6, account.getFailedLoginAttempts());
    }

    @Test
    void successfulLoginBeforeLockResetsAttemptState() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("bad credentials"))
                .thenReturn(authenticatedPrincipal());
        assertThrows(LoginAttemptException.class, () -> service.login(request("wrong")));
        assertEquals(1, account.getFailedLoginAttempts());

        prepareSessionCreation();
        service.login(request("correct"));

        assertEquals(0, account.getFailedLoginAttempts());
        assertNull(account.getFirstFailedAttemptAt());
        assertNull(account.getLastFailedLoginAt());
        assertNull(account.getAccountLockedUntil());
    }

    @Test
    void expiredLockAutomaticallyClearsAndBeginsNewFailureWindow() {
        account.setFailedLoginAttempts(6);
        account.setFirstFailedAttemptAt(NOW_LOCAL.minusHours(1));
        account.setLastFailedLoginAt(NOW_LOCAL.minusHours(1));
        account.setAccountLockedUntil(NOW_LOCAL.minusSeconds(1));
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("bad credentials"));

        LoginAttemptException response = assertThrows(LoginAttemptException.class, () -> service.login(request("wrong")));

        assertEquals(401, response.getStatus().value());
        assertEquals(5, response.getRemainingAttempts());
        assertEquals(1, account.getFailedLoginAttempts());
        assertEquals(NOW_LOCAL, account.getFirstFailedAttemptAt());
        assertEquals(NOW_LOCAL, account.getLastFailedLoginAt());
        assertNull(account.getAccountLockedUntil());
    }

    @Test
    void failureOutsideOneHourWindowStartsANewCounter() {
        account.setFailedLoginAttempts(5);
        account.setFirstFailedAttemptAt(NOW_LOCAL.minusSeconds(3601));
        account.setLastFailedLoginAt(NOW_LOCAL.minusSeconds(3601));
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("bad credentials"));

        LoginAttemptException response = assertThrows(LoginAttemptException.class, () -> service.login(request("wrong")));

        assertEquals(401, response.getStatus().value());
        assertEquals(5, response.getRemainingAttempts());
        assertEquals(1, account.getFailedLoginAttempts());
        assertEquals(NOW_LOCAL, account.getFirstFailedAttemptAt());
    }

    private void prepareSessionCreation() {
        when(userRepository.getReferenceById(19L)).thenReturn(account);
        when(userRepository.findById(19L)).thenReturn(Optional.of(account));
        when(refreshTokenRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            RefreshToken token = invocation.getArgument(0);
            token.setId(91L);
            return token;
        });
    }

    private Authentication authenticatedPrincipal() {
        SmartServeUserDetails principal = new SmartServeUserDetails(19L, "lock@example.com", "bcrypt-hash", "USER", true, null);
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    private LoginRequest request(String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail("Lock@Example.com");
        request.setPassword(password);
        return request;
    }

    private User user() {
        Role role = new Role();
        role.setName(RoleName.USER);
        User user = new User();
        user.setId(19L);
        user.setFullName("Lockout User");
        user.setEmail("lock@example.com");
        user.setPassword("bcrypt-hash");
        user.setPhoneNumber("1234567890");
        user.setIsActive(true);
        user.setRole(role);
        user.setFailedLoginAttempts(0);
        return user;
    }
}
