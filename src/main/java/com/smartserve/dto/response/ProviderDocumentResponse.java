package com.smartserve.dto.response;

import java.time.LocalDateTime;

import com.smartserve.entity.ProviderDocumentStatus;
import com.smartserve.entity.ProviderDocumentType;

public record ProviderDocumentResponse(Long id, ProviderDocumentType documentType, String originalFileName,
        String contentType, Long fileSize, LocalDateTime uploadedAt, ProviderDocumentStatus verificationStatus,
        LocalDateTime reviewedAt, String rejectionReason) { }
