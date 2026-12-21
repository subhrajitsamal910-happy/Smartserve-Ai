package com.smartserve.dto.response;

import java.util.Map;
import com.smartserve.entity.BookingStatus;

public record BookingStatisticsResponse(long total, Map<BookingStatus, Long> counts) { }
