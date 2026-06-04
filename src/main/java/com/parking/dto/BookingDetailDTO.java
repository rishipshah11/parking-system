package com.parking.dto;

import com.parking.domain.Booking;
import com.parking.domain.ParkingSlot;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingDetailDTO {

    private String bookingId;
    private String slotCode;
    private Integer floorNumber;
    private String vehicleNumber;
    private ParkingSlot.VehicleType vehicleType;
    private LocalDateTime entryTime;
    private LocalDateTime exitTime;
    private BigDecimal hoursParked;
    private BigDecimal baseAmount;
    private BigDecimal taxAmount;
    private BigDecimal totalAmount;
    private Booking.BookingStatus bookingStatus;
    private Booking.PaymentStatus paymentStatus;
}
