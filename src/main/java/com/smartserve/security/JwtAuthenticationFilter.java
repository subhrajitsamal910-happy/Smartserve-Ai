package com.smartserve.security;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.smartserve.repository.RefreshTokenRepository;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    public JwtAuthenticationFilter(JwtService jwtService, CustomUserDetailsService userDetailsService,
            RefreshTokenRepository refreshTokenRepository, Clock clock) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.equals("/swagger-ui.html")
                || path.startsWith("/swagger-ui/")
                || path.equals("/v3/api-docs")
                || path.startsWith("/v3/api-docs/")
                || path.equals("/swagger-resources")
                || path.startsWith("/swagger-resources/")
                || path.startsWith("/webjars/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            Claims claims = jwtService.parse(header.substring(7));
            if (claims != null) {
                try {
                    Object userIdClaim = claims.get("uid");
                    Object sessionIdClaim = claims.get("sid");
                    Long userId = userIdClaim instanceof Number number ? number.longValue() : null;
                    Long sessionId = sessionIdClaim instanceof Number number ? number.longValue() : null;
                    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
                    if (userId != null && sessionId != null && refreshTokenRepository.findById(sessionId)
                            .filter(session -> !Boolean.TRUE.equals(session.getRevoked())
                                    && sessionExpiry(session).isAfter(now)
                                    && session.getUser().getId().equals(userId)).isPresent()) {
                        SmartServeUserDetails loaded = (SmartServeUserDetails) userDetailsService
                                .loadUserByUsername(claims.getSubject());
                        if (loaded.isEnabled() && loaded.getId().equals(userId)
                                && loaded.getRole().equals(claims.get("role", String.class))) {
                            SmartServeUserDetails principal = new SmartServeUserDetails(loaded.getId(),
                                    loaded.getUsername(), loaded.getPassword(), loaded.getRole(), true, sessionId);
                            UsernamePasswordAuthenticationToken authentication =
                                    new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                        }
                    }
                } catch (RuntimeException ignored) {
                    SecurityContextHolder.clearContext();
                }
            }
        }
        chain.doFilter(request, response);
    }

    private LocalDateTime sessionExpiry(com.smartserve.entity.RefreshToken session) {
        return session.getAbsoluteExpiryDate() != null ? session.getAbsoluteExpiryDate() : LocalDateTime.MIN;
    }
}
