package com.parking.event;

import com.parking.domain.ParkingSlot;
import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SlotBookedEvent {

    private String bookingId;
    private String slotCode;
    private Integer floorNumber;
    private String vehicleNumber;
    private ParkingSlot.VehicleType vehicleType;
    private LocalDateTime entryTime;
    private LocalDateTime occurredAt;
}
