package com.smartserve.entity;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "provider_documents", indexes = {
        @Index(name = "idx_provider_document_profile_type", columnList = "provider_profile_id, document_type"),
        @Index(name = "idx_provider_document_status", columnList = "verification_status")
})
@Getter
@Setter
@NoArgsConstructor
public class ProviderDocument {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_profile_id", nullable = false)
    private ProviderProfile providerProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_user_id")
    private User reviewedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replaces_document_id")
    private ProviderDocument replacesDocument;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ProviderDocumentType documentType;

    @Column(nullable = false, length = 500)
    private String storageReference;

    @Column(nullable = false, length = 100)
    private String originalFileName;

    @Column(nullable = false, length = 100)
    private String contentType;

    @Column(nullable = false)
    private Long fileSize;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", length = 20)
    private ProviderDocumentStatus verificationStatus = ProviderDocumentStatus.PENDING;

    private LocalDateTime reviewedAt;

    private LocalDateTime archivedAt;

    @Column(length = 500)
    private String rejectionReason;

    @Column(nullable = false)
    private LocalDateTime uploadedAt;

    @PrePersist
    protected void onCreate() {
        if (uploadedAt == null) uploadedAt = LocalDateTime.now(ZoneOffset.UTC);
        if (verificationStatus == null) verificationStatus = ProviderDocumentStatus.PENDING;
    }
}
