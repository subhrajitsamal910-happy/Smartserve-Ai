package com.smartserve.notification.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateNotificationPreferencesRequest(
        @NotNull Boolean inAppEnabled,
        @NotNull Boolean emailEnabled,
        @NotNull Boolean bookingNotificationsEnabled,
        @NotNull Boolean accountNotificationsEnabled,
        @NotNull Boolean serviceNotificationsEnabled) { }
