package com.smartserve.notification.dto;

import java.time.LocalDateTime;

import com.smartserve.notification.enums.NotificationType;

public record NotificationResponse(Long id, String title, String message, NotificationType notificationType,
        String referenceType, Long referenceId, boolean read, LocalDateTime createdAt, LocalDateTime readAt) { }
