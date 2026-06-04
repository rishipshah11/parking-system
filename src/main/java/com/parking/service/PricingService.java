package com.parking.service;

import com.parking.domain.Booking;
import com.parking.domain.ParkingSlot;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Strategy Pattern: pricing rules per vehicle type.
 * Rates loaded from application.yml — no hardcoding.
 * Tax: 18% GST flat. Minimum charge: 1 hour.
 * EV surcharge: extra charging fee added to base.
 */
@Slf4j
@Service
public class PricingService {

    @Value("${parking.pricing.two-wheeler-rate-per-hour:20}")
    private BigDecimal twoWheelerRate;

    @Value("${parking.pricing.four-wheeler-rate-per-hour:50}")
    private BigDecimal fourWheelerRate;

    @Value("${parking.pricing.ev-rate-per-hour:40}")
    private BigDecimal evRate;

    @Value("${parking.pricing.ev-charging-fee:15}")
    private BigDecimal evChargingFee;

    private static final BigDecimal TAX_RATE  = new BigDecimal("0.18");
    private static final BigDecimal MIN_HOURS = BigDecimal.ONE;

    public BigDecimal getRatePerHour(ParkingSlot.VehicleType vehicleType) {
        return switch (vehicleType) {
            case TWO_WHEELER  -> twoWheelerRate;
            case FOUR_WHEELER -> fourWheelerRate;
            case EV           -> evRate;
        };
    }

    /**
     * Computes final charges when the vehicle exits.
     * Applies ceiling rounding (partial hour = full hour charge).
     * Updates the booking entity in-place.
     */
    public void computeFinalPrice(Booking booking) {
        LocalDateTime exit    = LocalDateTime.now();
        booking.setExitTime(exit);

        Duration duration = Duration.between(booking.getEntryTime(), exit);
        double   rawHours = duration.toMinutes() / 60.0;
        BigDecimal hours  = BigDecimal.valueOf(Math.ceil(rawHours));

        if (hours.compareTo(MIN_HOURS) < 0) {
            hours = MIN_HOURS;  // minimum 1-hour charge
        }
        booking.setHoursParked(hours);

        BigDecimal base = getRatePerHour(booking.getVehicleType()).multiply(hours);

        if (booking.getVehicleType() == ParkingSlot.VehicleType.EV) {
            base = base.add(evChargingFee);
        }

        BigDecimal tax   = base.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = base.add(tax).setScale(2, RoundingMode.HALF_UP);

        booking.setBaseAmount(base.setScale(2, RoundingMode.HALF_UP));
        booking.setTaxAmount(tax);
        booking.setTotalAmount(total);

        log.info("Price computed — bookingId={} hours={} base={} tax={} total={}",
                booking.getId(), hours, base, tax, total);
    }
}
