package com.smartserve.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartserve.dto.request.BookingReasonRequest;
import com.smartserve.dto.request.CreateBookingRequest;
import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.BookingResponse;
import com.smartserve.dto.response.BookingStatusHistoryResponse;
import com.smartserve.dto.response.PageResponse;
import com.smartserve.entity.BookingStatus;
import com.smartserve.entity.RoleName;
import com.smartserve.security.SmartServeUserDetails;
import com.smartserve.service.BookingManagementService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/customer/bookings")
@PreAuthorize("hasRole('USER')")
public class CustomerBookingController {
    private final BookingManagementService bookings;

    public CustomerBookingController(BookingManagementService bookings) {
        this.bookings = bookings;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BookingResponse>> create(Authentication auth,
            @Valid @RequestBody CreateBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Booking request created.",
                bookings.create(userId(auth), request)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<BookingResponse>>> list(Authentication auth,
            @RequestParam(required = false) BookingStatus status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction) {
        Page<BookingResponse> result = bookings.customerBookings(userId(auth), status, page, size, sortBy, direction);
        return ResponseEntity.ok(ApiResponse.success("Customer bookings retrieved.", PageResponse.from(result)));
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<PageResponse<BookingResponse>>> history(Authentication auth,
            @RequestParam(required = false) BookingStatus status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction) {
        return list(auth, status, page, size, sortBy, direction);
    }

    @GetMapping("/{bookingId}")
    public ResponseEntity<ApiResponse<BookingResponse>> get(Authentication auth, @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Booking retrieved.", bookings.customerBooking(userId(auth), bookingId)));
    }

    @GetMapping("/{bookingId}/history")
    public ResponseEntity<ApiResponse<java.util.List<BookingStatusHistoryResponse>>> statusHistory(Authentication auth,
            @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Booking status history retrieved.",
                bookings.history(bookingId, userId(auth), RoleName.USER)));
    }

    @PatchMapping("/{bookingId}/cancel")
    public ResponseEntity<ApiResponse<BookingResponse>> cancel(Authentication auth, @PathVariable Long bookingId,
            @Valid @RequestBody BookingReasonRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Booking cancelled.",
                bookings.cancelCustomer(userId(auth), bookingId, request.getReason())));
    }

    private Long userId(Authentication auth) {
        return ((SmartServeUserDetails) auth.getPrincipal()).getId();
    }
}
