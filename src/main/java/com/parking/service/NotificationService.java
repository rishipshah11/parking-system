package com.parking.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Notification Service — called by Kafka consumers (fully async).
 * Booking response is returned to the client BEFORE this runs.
 * In production: integrate Twilio (SMS) or SendGrid (Email).
 */
@Slf4j
@Service
public class NotificationService {

    public void sendBookingConfirmation(String vehicleNumber,
                                        String bookingId,
                                        String slotCode) {
        log.info("[Notification] Booking confirmation — vehicle={} slot={} bookingId={}",
                vehicleNumber, slotCode, bookingId);
        // TODO: twilioClient.messages.create(vehicleNumber,
        //         "Slot " + slotCode + " booked. ID: " + bookingId);
    }

    public void sendParkingReceipt(String vehicleNumber,
                                    String bookingId,
                                    BigDecimal totalAmount) {
        log.info("[Notification] Receipt — vehicle={} bookingId={} amount={}",
                vehicleNumber, bookingId, totalAmount);
        // TODO: twilioClient.messages.create(vehicleNumber,
        //         "Parking receipt: ₹" + totalAmount + " | ID: " + bookingId);
    }
}
