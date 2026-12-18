package com.smartserve.dto.response;

import java.time.LocalDateTime;

import com.smartserve.entity.ProviderApprovalStatus;

public record ProviderApprovalStatusResponse(ProviderApprovalStatus approvalStatus, LocalDateTime approvalDate,
        String rejectionReason, String businessName, String email) { }
