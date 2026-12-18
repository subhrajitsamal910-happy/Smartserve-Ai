package com.smartserve.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "email_verification_records",
    uniqueConstraints = @UniqueConstraint(name = "uk_email_verification_token_hash", columnNames = "token_hash"),
    indexes = @Index(name = "idx_email_verification_email", columnList = "email"))
@Getter
@Setter
@NoArgsConstructor
public class EmailVerificationRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    private LocalDateTime consumedAt;

    @Column(nullable = false)
    private Boolean revoked = false;

    @Column(nullable = false)
    private Integer attempts = 0;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime lastSentAt;

    @jakarta.persistence.PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now(java.time.ZoneOffset.UTC);
        if (attempts == null) attempts = 0;
        if (revoked == null) revoked = false;
    }
}
