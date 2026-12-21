package com.smartserve.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import com.smartserve.entity.BookingStatus;
import com.smartserve.entity.PricingType;

public record BookingResponse(Long id, String bookingReference, Long customerId, String customerName,
        Long providerId, String providerName, Long serviceId, String serviceName, String categoryName,
        LocalDate bookingDate, LocalTime startTime, LocalTime endTime, String serviceAddress,
        String customerNotes, String additionalRequirements, BigDecimal bookingPrice, PricingType pricingType,
        BookingStatus status, String rejectionReason, String cancellationReason, LocalDateTime createdAt,
        LocalDateTime acceptedAt, LocalDateTime confirmedAt, LocalDateTime rejectedAt, LocalDateTime startedAt,
        LocalDateTime completedAt, LocalDateTime cancelledAt, Long version) { }
