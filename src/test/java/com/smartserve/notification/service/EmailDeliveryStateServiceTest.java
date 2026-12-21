package com.smartserve.notification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.smartserve.notification.entity.EmailDelivery;
import com.smartserve.notification.enums.EmailDeliveryStatus;
import com.smartserve.notification.repository.EmailDeliveryRepository;

@ExtendWith(MockitoExtension.class)
class EmailDeliveryStateServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-21T12:00:00Z");

    @Mock private EmailDeliveryRepository deliveries;
    private EmailDeliveryStateService service;
    private EmailDelivery delivery;

    @BeforeEach
    void setUp() {
        service = new EmailDeliveryStateService(deliveries, Clock.fixed(NOW, ZoneOffset.UTC), 2, 30);
        delivery = new EmailDelivery();
        delivery.setId(7L);
        delivery.setEventKey("event-7");
        delivery.setRecipientEmail("person@example.test");
        delivery.setSubject("Subject");
        delivery.setBody("Body");
        delivery.setStatus(EmailDeliveryStatus.PENDING);
        delivery.setNextAttemptAt(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
    }

    @Test
    void claimsDueEmailAndRetriesFailureWithBackoffThenExhaustsAttempts() {
        when(deliveries.findByIdForUpdate(7L)).thenReturn(Optional.of(delivery));
        EmailDeliveryStateService.DeliveryMessage claimed = service.claim(7L, 10).orElseThrow();
        assertEquals("person@example.test", claimed.recipient());
        assertEquals(1, delivery.getAttemptCount());
        assertEquals(EmailDeliveryStatus.PROCESSING, delivery.getStatus());

        service.failed(7L, "MailSendException");
        verify(deliveries, org.mockito.Mockito.times(2)).findByIdForUpdate(7L);
        assertEquals(EmailDeliveryStatus.PENDING, delivery.getStatus());
        assertEquals(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).plusSeconds(30), delivery.getNextAttemptAt());
        assertEquals("Email delivery failed (MailSendException).", delivery.getSafeErrorSummary());

        delivery.setNextAttemptAt(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        assertTrue(service.claim(7L, 10).isPresent());
        service.failed(7L, "MailSendException");
        assertEquals(EmailDeliveryStatus.FAILED, delivery.getStatus());
        assertEquals(2, delivery.getAttemptCount());
        assertEquals(null, delivery.getNextAttemptAt());
        assertFalse(service.claim(7L, 10).isPresent());
    }

    @Test
    void staleProcessingClaimCanBeRecoveredAfterWorkerInterruption() {
        delivery.setStatus(EmailDeliveryStatus.PROCESSING);
        delivery.setLastAttemptAt(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).minusMinutes(11));
        delivery.setNextAttemptAt(null);
        when(deliveries.findByIdForUpdate(7L)).thenReturn(Optional.of(delivery));

        assertTrue(service.claim(7L, 10).isPresent());
        assertEquals(1, delivery.getAttemptCount());
        assertEquals(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC), delivery.getLastAttemptAt());
    }
}
