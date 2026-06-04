package com.parking.event;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SlotReleasedEvent {

    private String bookingId;
    private String slotCode;
    private Integer floorNumber;
    private String vehicleNumber;
    private BigDecimal totalAmount;
    private String paymentStatus;
    private LocalDateTime exitTime;
    private LocalDateTime occurredAt;
}
