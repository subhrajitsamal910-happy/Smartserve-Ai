package com.smartserve.dto.response;

import java.time.LocalDateTime;

import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.entity.ProviderApprovalStatus;

public record AdminProviderResponse(Long id, String name, String email, String phoneNumber,
        String profilePhotoUrl, Integer professionalExperience, String serviceLocation,
        ProviderApprovalStatus approvalStatus, IdentityVerificationStatus verificationStatus,
        String accountStatus, LocalDateTime registrationDate) { }
