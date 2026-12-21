package com.smartserve.service;

import java.time.LocalDateTime;
import com.smartserve.entity.BookingStatus;

public record BookingDomainEvent(Long bookingId, String bookingReference, Long customerId, Long providerUserId,
        BookingStatus status, LocalDateTime occurredAt) { }
