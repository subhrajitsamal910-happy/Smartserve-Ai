package com.smartserve.notification.service;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.entity.Booking;
import com.smartserve.entity.BookingStatus;
import com.smartserve.exception.MarketplaceResourceNotFoundException;
import com.smartserve.notification.enums.NotificationType;
import com.smartserve.repository.BookingRepository;
import com.smartserve.service.BookingDomainEvent;

@Component
public class BookingNotificationListener {
    private final BookingRepository bookings;
    private final NotificationService notifications;

    public BookingNotificationListener(BookingRepository bookings, NotificationService notifications) {
        this.bookings = bookings;
        this.notifications = notifications;
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingChanged(BookingDomainEvent event) {
        Booking booking = bookings.findDetailedById(event.bookingId())
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Booking"));
        String serviceName = booking.getProviderService().getServiceName();
        if (serviceName == null || serviceName.isBlank()) serviceName = booking.getProviderService().getSpecificServicesOffered();
        String details = "Booking " + booking.getBookingReference() + " for " + serviceName + " on " + booking.getBookingDate() + ".";
        NotificationRequestedEvent request = switch (event.status()) {
            case PENDING -> requested(booking.getProvider().getUser().getId(), booking, "BOOKING_CREATED",
                    NotificationType.BOOKING_CREATED, "New service booking", "A customer requested " + details);
            case ACCEPTED -> requested(booking.getCustomer().getId(), booking, "BOOKING_ACCEPTED",
                    NotificationType.BOOKING_ACCEPTED, "Booking accepted", details + " The provider accepted your request.");
            case REJECTED -> requested(booking.getCustomer().getId(), booking, "BOOKING_REJECTED",
                    NotificationType.BOOKING_REJECTED, "Booking update", details + " The provider could not accept this booking.");
            case IN_PROGRESS -> requested(booking.getCustomer().getId(), booking, "SERVICE_STARTED",
                    NotificationType.SERVICE_STARTED, "Service started", "Your provider has started " + details);
            case COMPLETED -> requested(booking.getCustomer().getId(), booking, "SERVICE_COMPLETED",
                    NotificationType.SERVICE_COMPLETED, "Service completed", "Your provider has completed " + details);
            case CANCELLED -> cancellation(booking, details);
            case CONFIRMED -> null;
        };
        if (request != null) notifications.create(request);
    }

    private NotificationRequestedEvent cancellation(Booking booking, String details) {
        if (booking.getCancelledBy() == null) return null;
        Long actorId = booking.getCancelledBy().getId();
        Long recipientId = actorId.equals(booking.getCustomer().getId())
                ? booking.getProvider().getUser().getId() : booking.getCustomer().getId();
        String actor = actorId.equals(booking.getCustomer().getId()) ? "The customer" : "The provider";
        return requested(recipientId, booking, "BOOKING_CANCELLED", NotificationType.BOOKING_CANCELLED,
                "Booking cancelled", actor + " cancelled " + details);
    }

    private NotificationRequestedEvent requested(Long recipientId, Booking booking, String keySuffix,
            NotificationType type, String title, String message) {
        return new NotificationRequestedEvent(recipientId,
                "booking:" + booking.getId() + ":" + keySuffix.toLowerCase(), title, message, type,
                "BOOKING", booking.getId(), "Smart Serve AI booking update", message);
    }
}
