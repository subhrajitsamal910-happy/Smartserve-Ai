package com.smartserve.dto.response;

import java.time.LocalDateTime;

import com.smartserve.entity.AdminActionType;
import com.smartserve.entity.AuditTargetType;

public record AdminAuditLogResponse(Long id, Long adminId, String adminEmail, AdminActionType action,
        AuditTargetType targetType, Long targetId, String previousStatus, String newStatus,
        String reason, LocalDateTime timestamp) { }
