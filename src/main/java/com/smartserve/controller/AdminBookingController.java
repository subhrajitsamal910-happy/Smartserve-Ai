package com.smartserve.controller;

import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.BookingResponse;
import com.smartserve.dto.response.BookingStatisticsResponse;
import com.smartserve.dto.response.BookingStatusHistoryResponse;
import com.smartserve.dto.response.PageResponse;
import com.smartserve.entity.BookingStatus;
import com.smartserve.entity.RoleName;
import com.smartserve.security.SmartServeUserDetails;
import com.smartserve.service.BookingManagementService;

@RestController
@RequestMapping("/api/admin/bookings")
@PreAuthorize("hasRole('ADMIN')")
public class AdminBookingController {
    private final BookingManagementService bookings;

    public AdminBookingController(BookingManagementService bookings) {
        this.bookings = bookings;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<BookingResponse>>> list(Authentication auth,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) Long customerId, @RequestParam(required = false) Long providerId,
            @RequestParam(required = false) Long bookingId, @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction) {
        Page<BookingResponse> result = bookings.adminBookings(userId(auth), status, customerId, providerId, from, to,
                bookingId, page, size, sortBy, direction);
        return ResponseEntity.ok(ApiResponse.success("Bookings retrieved.", PageResponse.from(result)));
    }

    @GetMapping("/statistics")
    public ResponseEntity<ApiResponse<BookingStatisticsResponse>> statistics(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.success("Booking statistics retrieved.", bookings.statistics(userId(auth))));
    }

    @GetMapping("/status/{status}")
    public ResponseEntity<ApiResponse<PageResponse<BookingResponse>>> byStatus(Authentication auth, @PathVariable BookingStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        Page<BookingResponse> result = bookings.adminBookings(userId(auth), status, null, null, null, null, null, page, size, "createdAt", "DESC");
        return ResponseEntity.ok(ApiResponse.success("Bookings retrieved.", PageResponse.from(result)));
    }

    @GetMapping("/{bookingId}")
    public ResponseEntity<ApiResponse<BookingResponse>> get(Authentication auth, @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Booking retrieved.", bookings.adminBooking(userId(auth), bookingId)));
    }

    @GetMapping("/{bookingId}/history")
    public ResponseEntity<ApiResponse<java.util.List<BookingStatusHistoryResponse>>> statusHistory(Authentication auth,
            @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Booking status history retrieved.", bookings.history(bookingId, userId(auth), RoleName.ADMIN)));
    }

    private Long userId(Authentication auth) {
        return ((SmartServeUserDetails) auth.getPrincipal()).getId();
    }
}
