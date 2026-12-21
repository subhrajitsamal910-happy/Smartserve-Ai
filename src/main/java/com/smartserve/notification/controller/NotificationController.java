package com.smartserve.notification.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.PageResponse;
import com.smartserve.notification.dto.NotificationPreferencesResponse;
import com.smartserve.notification.dto.NotificationResponse;
import com.smartserve.notification.dto.UpdateNotificationPreferencesRequest;
import com.smartserve.notification.service.NotificationService;
import com.smartserve.security.SmartServeUserDetails;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("isAuthenticated()")
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> list(Authentication authentication,
            @RequestParam(required = false) Boolean read, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction) {
        Page<NotificationResponse> result = notifications.list(userId(authentication), read, page, size, sortBy, direction);
        return ResponseEntity.ok(ApiResponse.success("Notifications retrieved.", PageResponse.from(result)));
    }

    @GetMapping("/unread")
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> unread(Authentication authentication,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success("Unread notifications retrieved.",
                PageResponse.from(notifications.unread(userId(authentication), page, size))));
    }

    @GetMapping("/unread/count")
    public ResponseEntity<ApiResponse<Long>> unreadCount(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Unread notification count retrieved.",
                notifications.unreadCount(userId(authentication))));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markRead(Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Notification marked as read.", notifications.markRead(userId(authentication), id)));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<ApiResponse<Integer>> markAllRead(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Notifications marked as read.", notifications.markAllRead(userId(authentication))));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable Long id) {
        notifications.delete(userId(authentication), id);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @GetMapping("/preferences")
    public ResponseEntity<ApiResponse<NotificationPreferencesResponse>> preferences(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Notification preferences retrieved.", notifications.getPreferences(userId(authentication))));
    }

    @PutMapping("/preferences")
    public ResponseEntity<ApiResponse<NotificationPreferencesResponse>> updatePreferences(Authentication authentication,
            @Valid @RequestBody UpdateNotificationPreferencesRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Notification preferences updated.",
                notifications.updatePreferences(userId(authentication), request)));
    }

    private Long userId(Authentication authentication) {
        return ((SmartServeUserDetails) authentication.getPrincipal()).getId();
    }
}
