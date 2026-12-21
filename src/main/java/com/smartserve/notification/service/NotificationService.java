package com.smartserve.notification.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.entity.User;
import com.smartserve.exception.MarketplaceResourceNotFoundException;
import com.smartserve.notification.dto.NotificationPreferencesResponse;
import com.smartserve.notification.dto.NotificationResponse;
import com.smartserve.notification.dto.UpdateNotificationPreferencesRequest;
import com.smartserve.notification.entity.EmailDelivery;
import com.smartserve.notification.entity.Notification;
import com.smartserve.notification.entity.NotificationPreference;
import com.smartserve.notification.enums.EmailDeliveryStatus;
import com.smartserve.notification.enums.NotificationType;
import com.smartserve.notification.repository.EmailDeliveryRepository;
import com.smartserve.notification.repository.NotificationPreferenceRepository;
import com.smartserve.notification.repository.NotificationRepository;
import com.smartserve.repository.UserRepository;

@Service
public class NotificationService {
    private final NotificationRepository notifications;
    private final NotificationPreferenceRepository preferences;
    private final EmailDeliveryRepository deliveries;
    private final UserRepository users;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, NotificationPreferenceRepository preferences,
            EmailDeliveryRepository deliveries, UserRepository users, Clock clock) {
        this.notifications = notifications;
        this.preferences = preferences;
        this.deliveries = deliveries;
        this.users = users;
        this.clock = clock;
    }

    @Transactional
    public void create(NotificationRequestedEvent event) {
        if (event == null || event.recipientId() == null || blank(event.eventKey()) || event.eventKey().length() > 150
                || blank(event.title())
                || blank(event.message()) || event.type() == null) {
            throw new IllegalArgumentException("A complete notification event is required.");
        }
        if (deliveries.existsByEventKey(event.eventKey())) return;

        User recipient = users.findById(event.recipientId())
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Notification recipient"));
        NotificationPreference preference = preferences.findByUserId(recipient.getId()).orElse(null);
        boolean inAppEnabled = preference == null || preference.isInAppEnabled();
        boolean emailEnabled = preference == null || preference.isEmailEnabled();
        boolean categoryEnabled = !isBooking(event.type()) || preference == null || preference.isBookingNotificationsEnabled();
        categoryEnabled &= !isService(event.type()) || preference == null || preference.isServiceNotificationsEnabled();
        categoryEnabled &= !isAccount(event.type()) || preference == null || preference.isAccountNotificationsEnabled();

        EmailDelivery delivery = new EmailDelivery();
        delivery.setEventKey(event.eventKey());
        if (emailEnabled && categoryEnabled && !blank(recipient.getEmail())
                && !blank(event.emailSubject()) && !blank(event.emailBody())) {
            delivery.setRecipientEmail(recipient.getEmail());
            delivery.setSubject(limit(event.emailSubject().trim(), 160));
            delivery.setBody(limit(event.emailBody().trim(), 1000));
            delivery.setStatus(EmailDeliveryStatus.PENDING);
            delivery.setNextAttemptAt(now());
        } else {
            delivery.setStatus(EmailDeliveryStatus.SKIPPED);
        }
        try {
            deliveries.saveAndFlush(delivery);
        } catch (DataIntegrityViolationException duplicate) {
            return;
        }

        if (inAppEnabled && categoryEnabled) {
            Notification notification = new Notification();
            notification.setRecipient(recipient);
            notification.setTitle(limit(event.title().trim(), 120));
            notification.setMessage(limit(event.message().trim(), 1000));
            notification.setNotificationType(event.type());
            notification.setReferenceType(limitNullable(event.referenceType(), 40));
            notification.setReferenceId(event.referenceId());
            notification.setEventKey(event.eventKey());
            notifications.save(notification);
        }
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> list(Long userId, Boolean read, int page, int size, String sortBy, String direction) {
        PageRequest pageable = pageRequest(page, size, sortBy, direction);
        Page<Notification> result = read == null
                ? notifications.findAllByRecipientIdAndDeletedAtIsNull(userId, pageable)
                : notifications.findAllByRecipientIdAndReadAndDeletedAtIsNull(userId, read, pageable);
        return result.map(this::response);
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> unread(Long userId, int page, int size) {
        return notifications.findAllByRecipientIdAndReadFalseAndDeletedAtIsNull(userId,
                pageRequest(page, size, "createdAt", "DESC")).map(this::response);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notifications.countByRecipientIdAndReadFalseAndDeletedAtIsNull(userId);
    }

    @Transactional
    public NotificationResponse markRead(Long userId, Long id) {
        Notification notification = owned(userId, id);
        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(now());
        }
        return response(notification);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notifications.markAllRead(userId, now());
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Notification notification = owned(userId, id);
        notification.setDeletedAt(now());
    }

    @Transactional
    public NotificationPreferencesResponse getPreferences(Long userId) {
        return preferences.findByUserIdForUpdate(userId).map(this::preferenceResponse)
                .orElseGet(() -> preferenceResponse(createDefaultPreference(userId)));
    }

    @Transactional
    public NotificationPreferencesResponse updatePreferences(Long userId, UpdateNotificationPreferencesRequest request) {
        if (request == null) throw new IllegalArgumentException("Notification preferences are required.");
        NotificationPreference preference = preferences.findByUserIdForUpdate(userId)
                .orElseGet(() -> createDefaultPreference(userId));
        preference.setInAppEnabled(request.inAppEnabled());
        preference.setEmailEnabled(request.emailEnabled());
        preference.setBookingNotificationsEnabled(request.bookingNotificationsEnabled());
        preference.setAccountNotificationsEnabled(request.accountNotificationsEnabled());
        preference.setServiceNotificationsEnabled(request.serviceNotificationsEnabled());
        return preferenceResponse(preference);
    }

    private NotificationPreference createDefaultPreference(Long userId) {
        User user = users.findById(userId).orElseThrow(() -> new MarketplaceResourceNotFoundException("User"));
        NotificationPreference preference = new NotificationPreference();
        preference.setUser(user);
        return preferences.save(preference);
    }

    private Notification owned(Long userId, Long id) {
        return notifications.findByIdAndRecipientIdAndDeletedAtIsNull(id, userId)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Notification"));
    }

    private NotificationResponse response(Notification n) {
        return new NotificationResponse(n.getId(), n.getTitle(), n.getMessage(), n.getNotificationType(),
                n.getReferenceType(), n.getReferenceId(), n.isRead(), n.getCreatedAt(), n.getReadAt());
    }

    private NotificationPreferencesResponse preferenceResponse(NotificationPreference p) {
        return new NotificationPreferencesResponse(p.isInAppEnabled(), p.isEmailEnabled(),
                p.isBookingNotificationsEnabled(), p.isAccountNotificationsEnabled(),
                p.isServiceNotificationsEnabled(), p.getUpdatedAt());
    }

    private PageRequest pageRequest(int page, int size, String sortBy, String direction) {
        if (page < 0 || size < 1) throw new IllegalArgumentException("Page must be non-negative and size positive.");
        String sort = sortBy == null ? "createdAt" : sortBy;
        if (!List.of("createdAt", "id").contains(sort)) throw new IllegalArgumentException("Unsupported sort field.");
        Sort.Direction order = Sort.Direction.fromString(direction == null ? "DESC" : direction);
        return PageRequest.of(page, Math.min(size, 100), Sort.by(order, sort).and(Sort.by(order, "id")));
    }

    private boolean isBooking(NotificationType type) { return type.name().startsWith("BOOKING_"); }
    private boolean isService(NotificationType type) { return type == NotificationType.SERVICE_STARTED || type == NotificationType.SERVICE_COMPLETED; }
    private boolean isAccount(NotificationType type) {
        return type == NotificationType.REGISTRATION_SUCCESS || type == NotificationType.PROVIDER_APPROVED
                || type == NotificationType.PROVIDER_REJECTED || type == NotificationType.ACCOUNT_SUSPENDED
                || type == NotificationType.ACCOUNT_REACTIVATED;
    }
    private boolean blank(String value) { return value == null || value.isBlank(); }
    private String limit(String value, int max) { return value.length() <= max ? value : value.substring(0, max); }
    private String limitNullable(String value, int max) { return blank(value) ? null : limit(value.trim(), max); }
    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC); }
}