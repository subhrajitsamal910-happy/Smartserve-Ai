package com.smartserve.notification.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import com.smartserve.notification.repository.EmailDeliveryRepository;

@ExtendWith(MockitoExtension.class)
class EmailDeliveryWorkerTest {
    @Mock private EmailDeliveryRepository deliveries;
    @Mock private EmailDeliveryStateService state;
    @Mock private NotificationEmailSender sender;

    @Test
    void senderFailureIsRecordedAndDoesNotEscapeWorker() {
        when(deliveries.findDueIds(any(), any(), any(PageRequest.class))).thenReturn(List.of(19L));
        when(state.claim(19L, 10)).thenReturn(Optional.of(new EmailDeliveryStateService.DeliveryMessage(
                19L, "recipient@example.test", "Subject", "Body")));
        doThrow(new IllegalStateException("SMTP unavailable"))
                .when(sender).send("recipient@example.test", "Subject", "Body");
        EmailDeliveryWorker worker = worker();

        worker.processDueDeliveries();

        verify(state).failed(19L, "IllegalStateException");
    }

    @Test
    void successfulSendMarksDeliverySent() {
        when(deliveries.findDueIds(any(), any(), any(PageRequest.class))).thenReturn(List.of(20L));
        when(state.claim(20L, 10)).thenReturn(Optional.of(new EmailDeliveryStateService.DeliveryMessage(
                20L, "recipient@example.test", "Subject", "Body")));
        EmailDeliveryWorker worker = worker();

        worker.processDueDeliveries();

        verify(sender).send("recipient@example.test", "Subject", "Body");
        verify(state).sent(20L);
    }

    private EmailDeliveryWorker worker() {
        return new EmailDeliveryWorker(deliveries, state, sender,
                Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC), 25, 10);
    }
}
