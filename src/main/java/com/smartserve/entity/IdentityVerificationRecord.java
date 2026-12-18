package com.smartserve.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "identity_verification_records",
    uniqueConstraints = @UniqueConstraint(name = "uk_identity_verification_reference", columnNames = "verification_reference"))
@Getter
@Setter
@NoArgsConstructor
public class IdentityVerificationRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(name = "verification_reference", nullable = false, length = 255)
    private String verificationReference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IdentityVerificationStatus status;

    @Column(length = 255)
    private String providerName;

    private LocalDateTime verifiedAt;

    private LocalDateTime expiresAt;

    @Column(length = 500)
    private String rejectionReason;
}
