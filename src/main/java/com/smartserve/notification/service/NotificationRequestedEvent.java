package com.smartserve.notification.service;

import com.smartserve.notification.enums.NotificationType;

public record NotificationRequestedEvent(Long recipientId, String eventKey, String title, String message,
        NotificationType type, String referenceType, Long referenceId, String emailSubject, String emailBody) { }
