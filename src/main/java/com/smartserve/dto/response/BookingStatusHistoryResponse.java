package com.smartserve.dto.response;

import java.time.LocalDateTime;
import com.smartserve.entity.BookingStatus;
import com.smartserve.entity.RoleName;

public record BookingStatusHistoryResponse(Long id, BookingStatus previousStatus, BookingStatus newStatus,
        Long changedById, RoleName changedByRole, String reason, LocalDateTime changedAt) { }
