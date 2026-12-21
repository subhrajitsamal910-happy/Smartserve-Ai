package com.smartserve.entity;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "provider_profiles")
@Getter
@Setter
@NoArgsConstructor
public class ProviderProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(length = 100) private String firstName;
    @Column(length = 100) private String lastName;
    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private Gender gender;
    private LocalDate dateOfBirth;

    @Column(length = 15) private String alternateMobileNumber;

    @Column(nullable = false, length = 150) private String businessName;
    @Column(nullable = false, length = 50) private String businessType;
    @Column(nullable = false, length = 1000) private String businessDescription;
    @Column(nullable = false) private Integer yearsOfExperience;
    @Column(length = 150) private String qualification;
    @Column(length = 15) private String businessContactNumber;
    @Column(length = 150) private String businessEmail;
    @Column(length = 255) private String businessLogo;
    @Column(length = 255) private String website;

    @Column(nullable = false, length = 100) private String houseBuildingNumber;
    @Column(nullable = false, length = 200) private String streetArea;
    @Column(nullable = false, length = 100) private String city;
    @Column(nullable = false, length = 100) private String state;
    @Column(nullable = false, length = 10) private String pinCode;

    @Column(nullable = false, length = 50) private String governmentIdType;
    @Column(length = 30) private String governmentIdNumberMasked;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProviderApprovalStatus approvalStatus = ProviderApprovalStatus.PENDING;

    private LocalDateTime approvalDate;
    @Column(length = 500) private String approvalRejectionReason;

    private LocalDateTime suspendedAt;
    @Column(length = 500) private String suspensionReason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IdentityVerificationStatus identityVerificationStatus = IdentityVerificationStatus.PENDING;

    private LocalDateTime verificationSubmittedAt;
    private LocalDateTime verificationDecisionAt;
    @Column(length = 500) private String verificationRejectionReason;

    @Column(length = 255)
    private String identityVerificationReference;

    @OneToMany(mappedBy = "providerProfile")
    private List<ProviderService> services = new ArrayList<>();

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now(ZoneOffset.UTC);
        updatedAt = createdAt;
        if (verificationSubmittedAt == null) verificationSubmittedAt = createdAt;
    }
    @PreUpdate
    protected void onUpdate() { updatedAt = LocalDateTime.now(ZoneOffset.UTC); }
}