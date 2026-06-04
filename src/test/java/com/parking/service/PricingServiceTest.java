package com.parking.service;

import com.parking.domain.Booking;
import com.parking.domain.ParkingSlot;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class PricingServiceTest {

    @InjectMocks
    PricingService pricingService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(pricingService, "twoWheelerRate",   new BigDecimal("20"));
        ReflectionTestUtils.setField(pricingService, "fourWheelerRate",  new BigDecimal("50"));
        ReflectionTestUtils.setField(pricingService, "evRate",           new BigDecimal("40"));
        ReflectionTestUtils.setField(pricingService, "evChargingFee",    new BigDecimal("15"));
    }

    @Test
    @DisplayName("Four-wheeler: 2 hours = base ₹100, tax ₹18, total ₹118")
    void computeFinalPrice_fourWheeler_twoHours() {
        Booking booking = buildBooking(
                ParkingSlot.VehicleType.FOUR_WHEELER,
                LocalDateTime.now().minusHours(2));

        pricingService.computeFinalPrice(booking);

        assertThat(booking.getHoursParked()).isEqualByComparingTo("2");
        assertThat(booking.getBaseAmount()).isEqualByComparingTo("100.00");
        assertThat(booking.getTaxAmount()).isEqualByComparingTo("18.00");
        assertThat(booking.getTotalAmount()).isEqualByComparingTo("118.00");
    }

    @Test
    @DisplayName("Two-wheeler: 1 hour = base ₹20, tax ₹3.60, total ₹23.60")
    void computeFinalPrice_twoWheeler_oneHour() {
        Booking booking = buildBooking(
                ParkingSlot.VehicleType.TWO_WHEELER,
                LocalDateTime.now().minusHours(1));

        pricingService.computeFinalPrice(booking);

        assertThat(booking.getBaseAmount()).isEqualByComparingTo("20.00");
        assertThat(booking.getTotalAmount()).isEqualByComparingTo("23.60");
    }

    @Test
    @DisplayName("EV: 1 hour = base ₹40 + ₹15 charging fee = ₹55, total ₹64.90")
    void computeFinalPrice_ev_withChargingFee() {
        Booking booking = buildBooking(
                ParkingSlot.VehicleType.EV,
                LocalDateTime.now().minusHours(1));

        pricingService.computeFinalPrice(booking);

        assertThat(booking.getBaseAmount()).isEqualByComparingTo("55.00");  // 40 + 15
        assertThat(booking.getTotalAmount()).isEqualByComparingTo("64.90"); // 55 * 1.18
    }

    @Test
    @DisplayName("Partial hour is rounded up to full hour (ceil)")
    void computeFinalPrice_partialHour_ceiledToOneHour() {
        Booking booking = buildBooking(
                ParkingSlot.VehicleType.FOUR_WHEELER,
                LocalDateTime.now().minusMinutes(30));  // 30 min → charged as 1 hour

        pricingService.computeFinalPrice(booking);

        assertThat(booking.getHoursParked()).isEqualByComparingTo("1");
        assertThat(booking.getBaseAmount()).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("getRatePerHour returns correct rate per vehicle type")
    void getRatePerHour_returnsCorrectRate() {
        assertThat(pricingService.getRatePerHour(ParkingSlot.VehicleType.TWO_WHEELER))
                .isEqualByComparingTo("20");
        assertThat(pricingService.getRatePerHour(ParkingSlot.VehicleType.FOUR_WHEELER))
                .isEqualByComparingTo("50");
        assertThat(pricingService.getRatePerHour(ParkingSlot.VehicleType.EV))
                .isEqualByComparingTo("40");
    }

    private Booking buildBooking(ParkingSlot.VehicleType type, LocalDateTime entryTime) {
        return Booking.builder()
                .id("test-booking-001")
                .vehicleType(type)
                .entryTime(entryTime)
                .status(Booking.BookingStatus.ACTIVE)
                .paymentStatus(Booking.PaymentStatus.PENDING)
                .slot(ParkingSlot.builder()
                        .id(1L).slotCode("F1-FW-01")
                        .floorNumber(1).vehicleType(type)
                        .status(ParkingSlot.SlotStatus.OCCUPIED)
                        .build())
                .build();
    }
}
