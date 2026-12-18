package com.smartserve.dto.response;

import java.time.LocalDateTime;

import com.smartserve.entity.ProviderDocumentStatus;
import com.smartserve.entity.ProviderDocumentType;

public record AdminProviderDocumentResponse(
        Long id,
        Long providerId,
        String providerEmail,
        String providerBusinessName,
        ProviderDocumentType documentType,
        String originalFileName,
        String contentType,
        Long fileSize,
        LocalDateTime uploadedAt,
        ProviderDocumentStatus verificationStatus,
        LocalDateTime reviewedAt,
        String reviewedByEmail,
        String rejectionReason,
        Long replacesDocumentId) { }
