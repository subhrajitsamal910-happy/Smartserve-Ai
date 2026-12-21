package com.smartserve.notification.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.smartserve.notification.repository.EmailDeliveryRepository;

@Component
public class EmailDeliveryWorker {
    private static final Logger LOGGER = LoggerFactory.getLogger(EmailDeliveryWorker.class);
    private final EmailDeliveryRepository deliveries;
    private final EmailDeliveryStateService state;
    private final NotificationEmailSender sender;
    private final Clock clock;
    private final int batchSize;
    private final int staleMinutes;

    public EmailDeliveryWorker(EmailDeliveryRepository deliveries, EmailDeliveryStateService state,
            NotificationEmailSender sender, Clock clock,
            @Value("${smartserve.notifications.email.batch-size:25}") int batchSize,
            @Value("${smartserve.notifications.email.stale-minutes:10}") int staleMinutes) {
        this.deliveries = deliveries;
        this.state = state;
        this.sender = sender;
        this.clock = clock;
        this.batchSize = Math.max(1, Math.min(batchSize, 100));
        this.staleMinutes = Math.max(1, staleMinutes);
    }

    @Scheduled(fixedDelayString = "${smartserve.notifications.email.poll-interval-ms:15000}")
    public void processDueDeliveries() {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        List<Long> ids = deliveries.findDueIds(now, now.minusMinutes(staleMinutes), PageRequest.of(0, batchSize));
        for (Long id : ids) {
            try {
                state.claim(id, staleMinutes).ifPresent(this::send);
            } catch (RuntimeException exception) {
                LOGGER.warn("Email delivery worker could not claim record {} ({}).", id, exception.getClass().getSimpleName());
            }
        }
    }

    private void send(EmailDeliveryStateService.DeliveryMessage delivery) {
        try {
            sender.send(delivery.recipient(), delivery.subject(), delivery.body());
            state.sent(delivery.id());
        } catch (RuntimeException exception) {
            state.failed(delivery.id(), exception.getClass().getSimpleName());
            LOGGER.warn("Email delivery attempt failed for record {} ({}).", delivery.id(), exception.getClass().getSimpleName());
        }
    }
}
