package com.smartserve.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.smartserve.entity.Gender;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Customer profile information without authentication secrets")
public record CustomerProfileResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phoneNumber,
        Gender gender,
        LocalDate dateOfBirth,
        String profilePhotoUrl,
        String accountStatus,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) { }
