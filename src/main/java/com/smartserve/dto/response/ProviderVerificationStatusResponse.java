package com.smartserve.dto.response;

import java.time.LocalDateTime;
import java.util.List;

import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.entity.ProviderDocumentStatus;

public record ProviderVerificationStatusResponse(IdentityVerificationStatus identityStatus,
        List<ProviderDocumentResponse> documents, List<ProviderDocumentResponse> pendingDocuments,
        List<ProviderDocumentResponse> approvedDocuments, List<ProviderDocumentResponse> rejectedDocuments,
        LocalDateTime submittedAt, LocalDateTime lastReviewAt, String identityRejectionReason) { }
