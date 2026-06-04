package com.parking.event;

import com.parking.service.AnalyticsService;
import com.parking.service.NotificationService;
import com.parking.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * SYSTEM DESIGN — Kafka Consumers
 *
 * Consumer groups:
 *   notification-group   →  email / SMS confirmations
 *   analytics-group      →  occupancy metrics
 *   payment-retry-group  →  retries after circuit-breaker fallback
 *
 * MANUAL ack mode:
 *   Offset committed ONLY after successful processing.
 *   Failed processing → no ack → Kafka redelivers the message.
 *   All consumers are idempotent (safe to process same event twice).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ParkingEventConsumer {

    private final NotificationService notificationService;
    private final AnalyticsService    analyticsService;
    private final PaymentService      paymentService;

    // ── Booking Confirmation ──────────────────────────────────────
    @KafkaListener(
        topics           = ParkingEventPublisher.TOPIC_SLOT_BOOKED,
        groupId          = "notification-group",
        containerFactory = "manualAckContainerFactory"
    )
    public void onSlotBookedNotification(SlotBookedEvent event, Acknowledgment ack) {
        try {
            log.info("[Notification] Booking confirmed — bookingId={} vehicle={}",
                    event.getBookingId(), event.getVehicleNumber());
            notificationService.sendBookingConfirmation(
                    event.getVehicleNumber(), event.getBookingId(), event.getSlotCode());
            ack.acknowledge();
        } catch (Exception e) {
            log.error("[Notification] Failed for bookingId={} — will retry", event.getBookingId(), e);
            // No ack → Kafka redelivers
        }
    }

    // ── Analytics: same topic, independent consumer group ─────────
    @KafkaListener(
        topics           = ParkingEventPublisher.TOPIC_SLOT_BOOKED,
        groupId          = "analytics-group",
        containerFactory = "manualAckContainerFactory"
    )
    public void onSlotBookedAnalytics(SlotBookedEvent event, Acknowledgment ack) {
        try {
            analyticsService.recordBooking(event.getFloorNumber(), event.getVehicleType().name());
            analyticsService.updateOccupancyMetrics(event.getFloorNumber());
            ack.acknowledge();
        } catch (Exception e) {
            log.error("[Analytics] Failed to record booking event", e);
        }
    }

    // ── Release Receipt ───────────────────────────────────────────
    @KafkaListener(
        topics           = ParkingEventPublisher.TOPIC_SLOT_RELEASED,
        groupId          = "notification-group",
        containerFactory = "manualAckContainerFactory"
    )
    public void onSlotReleased(SlotReleasedEvent event, Acknowledgment ack) {
        try {
            log.info("[Notification] Sending receipt — bookingId={} amount={}",
                    event.getBookingId(), event.getTotalAmount());
            notificationService.sendParkingReceipt(
                    event.getVehicleNumber(), event.getBookingId(), event.getTotalAmount());
            ack.acknowledge();
        } catch (Exception e) {
            log.error("[Notification] Receipt failed for bookingId={}", event.getBookingId(), e);
        }
    }

    // ── Payment Retry (Circuit Breaker fallback handler) ──────────
    @KafkaListener(
        topics           = ParkingEventPublisher.TOPIC_PAYMENT_RETRY,
        groupId          = "payment-retry-group",
        containerFactory = "manualAckContainerFactory"
    )
    public void onPaymentRetry(PaymentRetryEvent event, Acknowledgment ack) {
        try {
            log.info("[PaymentRetry] Retrying — bookingId={} attempt={}",
                    event.getBookingId(), event.getRetryAttempt());
            paymentService.retryCharge(event.getBookingId());
            ack.acknowledge();
        } catch (Exception e) {
            log.error("[PaymentRetry] Failed for bookingId={} — check dead-letter topic",
                    event.getBookingId(), e);
        }
    }
}
