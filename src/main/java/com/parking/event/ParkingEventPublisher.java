package com.parking.event;

import com.parking.domain.ParkingSlot;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;

/**
 * SYSTEM DESIGN — Kafka Event Publisher
 *
 * Decouples the booking transaction from:
 *   - Notification service  (email / SMS)
 *   - Analytics service     (occupancy dashboards)
 *   - Payment retry service (circuit breaker fallback)
 *
 * Partition key = floorNumber  →  events from the same floor
 * always land on the same partition  →  ordering guaranteed per floor.
 *
 * Producer config: acks=all + enable.idempotence=true
 *   →  exactly-once delivery to the Kafka broker.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ParkingEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public static final String TOPIC_SLOT_BOOKED   = "parking.slot.booked";
    public static final String TOPIC_SLOT_RELEASED = "parking.slot.released";
    public static final String TOPIC_PAYMENT_RETRY = "parking.payment.retry";
    public static final String TOPIC_ALERTS        = "parking.alerts";

    public void publishSlotBooked(String bookingId, String slotCode,
                                   Integer floorNumber, String vehicleNumber,
                                   ParkingSlot.VehicleType vehicleType,
                                   LocalDateTime entryTime) {
        SlotBookedEvent event = SlotBookedEvent.builder()
                .bookingId(bookingId)
                .slotCode(slotCode)
                .floorNumber(floorNumber)
                .vehicleNumber(vehicleNumber)
                .vehicleType(vehicleType)
                .entryTime(entryTime)
                .occurredAt(LocalDateTime.now())
                .build();
        send(TOPIC_SLOT_BOOKED, String.valueOf(floorNumber), event);
    }

    public void publishSlotReleased(String bookingId, String slotCode,
                                     Integer floorNumber, String vehicleNumber,
                                     BigDecimal totalAmount, String paymentStatus) {
        SlotReleasedEvent event = SlotReleasedEvent.builder()
                .bookingId(bookingId)
                .slotCode(slotCode)
                .floorNumber(floorNumber)
                .vehicleNumber(vehicleNumber)
                .totalAmount(totalAmount)
                .paymentStatus(paymentStatus)
                .exitTime(LocalDateTime.now())
                .occurredAt(LocalDateTime.now())
                .build();
        send(TOPIC_SLOT_RELEASED, slotCode, event);
    }

    public void publishPaymentRetry(String bookingId) {
        send(TOPIC_PAYMENT_RETRY, bookingId, new PaymentRetryEvent(bookingId));
    }

    public void publishLotFullAlert(Integer floorNumber, String vehicleType) {
        LotAlertEvent event = LotAlertEvent.builder()
                .floorNumber(floorNumber)
                .vehicleType(vehicleType)
                .alertType("LOT_FULL")
                .message("No " + vehicleType + " slots on floor " + floorNumber)
                .occurredAt(LocalDateTime.now())
                .build();
        send(TOPIC_ALERTS, String.valueOf(floorNumber), event);
    }

    private void send(String topic, String key, Object payload) {
        CompletableFuture<SendResult<String, Object>> future =
                kafkaTemplate.send(topic, key, payload);
        future.whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Kafka publish failed — topic={} key={} error={}",
                        topic, key, ex.getMessage());
            } else {
                log.debug("Kafka published — topic={} partition={} offset={}",
                        topic,
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }
}
