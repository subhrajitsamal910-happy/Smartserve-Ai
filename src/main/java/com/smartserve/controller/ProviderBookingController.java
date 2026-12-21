package com.smartserve.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartserve.dto.request.BookingReasonRequest;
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
@RequestMapping("/api/provider/bookings")
@PreAuthorize("hasRole('SERVICE_PROVIDER')")
public class ProviderBookingController {
    private final BookingManagementService bookings;

    public ProviderBookingController(BookingManagementService bookings) {
        this.bookings = bookings;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<BookingResponse>>> list(Authentication auth,
            @RequestParam(required = false) BookingStatus status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction) {
        return page(auth, status, page, size, sortBy, direction);
    }

    @GetMapping("/pending")
    public ResponseEntity<ApiResponse<PageResponse<BookingResponse>>> pending(Authentication auth,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return page(auth, BookingStatus.PENDING, page, size, "createdAt", "ASC");
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<PageResponse<BookingResponse>>> history(Authentication auth,
            @RequestParam(required = false) BookingStatus status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction) {
        return page(auth, status, page, size, sortBy, direction);
    }

    @GetMapping("/{bookingId}")
    public ResponseEntity<ApiResponse<BookingResponse>> get(Authentication auth, @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Booking retrieved.", bookings.providerBooking(userId(auth), bookingId)));
    }

    @GetMapping("/{bookingId}/history")
    public ResponseEntity<ApiResponse<java.util.List<BookingStatusHistoryResponse>>> statusHistory(Authentication auth,
            @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Booking status history retrieved.",
                bookings.history(bookingId, userId(auth), RoleName.SERVICE_PROVIDER)));
    }

    @PatchMapping("/{bookingId}/accept")
    public ResponseEntity<ApiResponse<BookingResponse>> accept(Authentication auth, @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Booking accepted.", bookings.accept(userId(auth), bookingId)));
    }

    @PatchMapping("/{bookingId}/confirm")
    public ResponseEntity<ApiResponse<BookingResponse>> confirm(Authentication auth, @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Booking confirmed.", bookings.confirm(userId(auth), bookingId)));
    }

    @PatchMapping("/{bookingId}/reject")
    public ResponseEntity<ApiResponse<BookingResponse>> reject(Authentication auth, @PathVariable Long bookingId,
            @Valid @RequestBody BookingReasonRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Booking rejected.", bookings.reject(userId(auth), bookingId, request.getReason())));
    }

    @PatchMapping("/{bookingId}/start")
    public ResponseEntity<ApiResponse<BookingResponse>> start(Authentication auth, @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Service started.", bookings.start(userId(auth), bookingId)));
    }

    @PatchMapping("/{bookingId}/complete")
    public ResponseEntity<ApiResponse<BookingResponse>> complete(Authentication auth, @PathVariable Long bookingId) {
        return ResponseEntity.ok(ApiResponse.success("Service completed.", bookings.complete(userId(auth), bookingId)));
    }

    @PatchMapping("/{bookingId}/cancel")
    public ResponseEntity<ApiResponse<BookingResponse>> cancel(Authentication auth, @PathVariable Long bookingId,
            @Valid @RequestBody BookingReasonRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Booking cancelled.", bookings.cancelProvider(userId(auth), bookingId, request.getReason())));
    }

    private ResponseEntity<ApiResponse<PageResponse<BookingResponse>>> page(Authentication auth, BookingStatus status,
            int page, int size, String sortBy, String direction) {
        Page<BookingResponse> result = bookings.providerBookings(userId(auth), status, page, size, sortBy, direction);
        return ResponseEntity.ok(ApiResponse.success("Provider bookings retrieved.", PageResponse.from(result)));
    }

    private Long userId(Authentication auth) {
        return ((SmartServeUserDetails) auth.getPrincipal()).getId();
    }
}
