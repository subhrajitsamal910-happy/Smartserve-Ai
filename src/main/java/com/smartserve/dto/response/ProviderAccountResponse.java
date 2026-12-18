package com.smartserve.dto.response;

import java.time.LocalDateTime;

import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.entity.ProviderApprovalStatus;

public record ProviderAccountResponse(Long providerId, String email, String accountStatus,
        LocalDateTime registrationDate, LocalDateTime updatedAt, ProviderApprovalStatus approvalStatus,
        IdentityVerificationStatus verificationStatus) { }
