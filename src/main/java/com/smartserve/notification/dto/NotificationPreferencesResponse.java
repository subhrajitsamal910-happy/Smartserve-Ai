package com.smartserve.notification.dto;

import java.time.LocalDateTime;

public record NotificationPreferencesResponse(boolean inAppEnabled, boolean emailEnabled,
        boolean bookingNotificationsEnabled, boolean accountNotificationsEnabled,
        boolean serviceNotificationsEnabled, LocalDateTime updatedAt) { }
