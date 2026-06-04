package com.parking.event;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentRetryEvent {

    private String bookingId;
    private int retryAttempt;
    private LocalDateTime scheduledAt;

    public PaymentRetryEvent(String bookingId) {
        this.bookingId     = bookingId;
        this.retryAttempt  = 1;
        this.scheduledAt   = LocalDateTime.now();
    }
}
