package com.smartserve.notification.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.notification.entity.EmailDelivery;
import com.smartserve.notification.enums.EmailDeliveryStatus;
import com.smartserve.notification.repository.EmailDeliveryRepository;

@Service
public class EmailDeliveryStateService {
    private final EmailDeliveryRepository deliveries;
    private final Clock clock;
    private final int maxAttempts;
    private final int retryBaseSeconds;

    public EmailDeliveryStateService(EmailDeliveryRepository deliveries, Clock clock,
            @Value("${smartserve.notifications.email.max-attempts:5}") int maxAttempts,
            @Value("${smartserve.notifications.email.retry-base-seconds:60}") int retryBaseSeconds) {
        this.deliveries = deliveries;
        this.clock = clock;
        this.maxAttempts = Math.max(1, Math.min(maxAttempts, 20));
        this.retryBaseSeconds = Math.max(1, Math.min(retryBaseSeconds, 3600));
    }

    @Transactional
    public Optional<DeliveryMessage> claim(Long id, int staleMinutes) {
        EmailDelivery delivery = deliveries.findByIdForUpdate(id).orElse(null);
        if (delivery == null) return Optional.empty();
        LocalDateTime now = now();
        boolean due = (delivery.getStatus() == EmailDeliveryStatus.PENDING || delivery.getStatus() == EmailDeliveryStatus.FAILED)
                && delivery.getNextAttemptAt() != null && !delivery.getNextAttemptAt().isAfter(now);
        boolean stale = delivery.getStatus() == EmailDeliveryStatus.PROCESSING && delivery.getLastAttemptAt() != null
                && !delivery.getLastAttemptAt().isAfter(now.minusMinutes(staleMinutes));
        if (!due && !stale) return Optional.empty();
        if (delivery.getAttemptCount() >= maxAttempts) {
            delivery.setStatus(EmailDeliveryStatus.FAILED);
            delivery.setSafeErrorSummary("Retry limit reached.");
            return Optional.empty();
        }
        delivery.setStatus(EmailDeliveryStatus.PROCESSING);
        delivery.setAttemptCount(delivery.getAttemptCount() + 1);
        delivery.setLastAttemptAt(now);
        delivery.setNextAttemptAt(null);
        return Optional.of(new DeliveryMessage(delivery.getId(), delivery.getRecipientEmail(), delivery.getSubject(), delivery.getBody()));
    }

    @Transactional
    public void sent(Long id) {
        deliveries.findByIdForUpdate(id).ifPresent(delivery -> {
            delivery.setStatus(EmailDeliveryStatus.SENT);
            delivery.setSentAt(now());
            delivery.setSafeErrorSummary(null);
            delivery.setNextAttemptAt(null);
        });
    }

    @Transactional
    public void failed(Long id, String errorType) {
        deliveries.findByIdForUpdate(id).ifPresent(delivery -> {
            delivery.setSafeErrorSummary("Email delivery failed (" + errorType + ").");
            if (delivery.getAttemptCount() >= maxAttempts) {
                delivery.setStatus(EmailDeliveryStatus.FAILED);
                delivery.setNextAttemptAt(null);
            } else {
                delivery.setStatus(EmailDeliveryStatus.PENDING);
                long multiplier = 1L << Math.min(delivery.getAttemptCount() - 1, 10);
                delivery.setNextAttemptAt(now().plusSeconds(Math.min(3600L, retryBaseSeconds * multiplier)));
            }
        });
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    public record DeliveryMessage(Long id, String recipient, String subject, String body) { }
}
