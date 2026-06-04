package com.parking.service;

import com.parking.exception.PaymentException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Payment Service — protected by Circuit Breaker in SlotAllocationService.
 *
 * In production: integrate Razorpay / Stripe / PayTM here.
 * If this service fails, Resilience4j Circuit Breaker opens after
 * 50% failure rate, and SlotAllocationService.releaseWithoutPayment()
 * fallback is triggered — slot is released and payment is retried via Kafka.
 */
@Slf4j
@Service
public class PaymentService {

    public String charge(String bookingId, BigDecimal amount, String vehicleNumber) {
        log.info("Charging payment — bookingId={} amount={} vehicle={}",
                bookingId, amount, vehicleNumber);

        // TODO: replace with real payment gateway call
        // RazorpayClient razorpay = new RazorpayClient(KEY_ID, KEY_SECRET);
        // JSONObject options = new JSONObject();
        // options.put("amount", amount.multiply(BigDecimal.valueOf(100)).intValue());
        // options.put("currency", "INR");
        // Payment payment = razorpay.payments.create(options);

        String transactionId = "TXN-" + System.currentTimeMillis();
        log.info("Payment successful — txnId={}", transactionId);
        return transactionId;
    }

    public void retryCharge(String bookingId) {
        log.info("Retrying payment — bookingId={}", bookingId);
        // Fetch booking, compute amount, attempt charge, update payment_status
    }
}
