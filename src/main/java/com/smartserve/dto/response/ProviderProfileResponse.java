package com.smartserve.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.smartserve.entity.Gender;
import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.entity.ProviderApprovalStatus;

public record ProviderProfileResponse(
        Long providerId,
        String firstName,
        String lastName,
        String email,
        String phoneNumber,
        Gender gender,
        LocalDate dateOfBirth,
        String profilePhotoUrl,
        String professionalBio,
        Integer experienceYears,
        List<String> skills,
        String qualification,
        String state,
        String city,
        String area,
        String postalCode,
        String accountStatus,
        ProviderApprovalStatus approvalStatus,
        IdentityVerificationStatus verificationStatus,
        Integer profileCompletion,
        LocalDateTime registrationDate,
        LocalDateTime updatedAt) { }
