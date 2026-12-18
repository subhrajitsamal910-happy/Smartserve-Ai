package com.smartserve.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.Clock;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {
    private final SecretKey signingKey;
    private final String issuer;
    private final long accessTtlSeconds;
    private final Clock clock;

    public JwtService(@Value("${smartserve.jwt.secret:}") String secret,
            @Value("${smartserve.jwt.issuer:smartserve-ai}") String issuer,
            @Value("${smartserve.jwt.access-ttl-seconds:900}") long accessTtlSeconds, Clock clock) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("SMARTSERVE_JWT_SECRET must contain at least 32 bytes.");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
        this.accessTtlSeconds = accessTtlSeconds;
        this.clock = clock;
    }

    public String createAccessToken(SmartServeUserDetails user, long sessionId, Instant sessionExpiresAt) {
        Instant now = clock.instant();
        Instant tokenExpiresAt = now.plusSeconds(accessTtlSeconds);
        if (sessionExpiresAt.isBefore(tokenExpiresAt)) tokenExpiresAt = sessionExpiresAt;
        return Jwts.builder().issuer(issuer).subject(user.getUsername())
                .claim("uid", user.getId()).claim("role", user.getRole()).claim("sid", sessionId)
                .issuedAt(Date.from(now)).expiration(Date.from(tokenExpiresAt))
                .signWith(signingKey).compact();
    }

    public Claims parse(String token) {
        try {
            return Jwts.parser().verifyWith(signingKey).requireIssuer(issuer)
                    .clock(() -> Date.from(clock.instant())).build()
                    .parseSignedClaims(token).getPayload();
        } catch (JwtException | IllegalArgumentException exception) {
            return null;
        }
    }

    public long getAccessTtlSeconds() { return accessTtlSeconds; }
}
