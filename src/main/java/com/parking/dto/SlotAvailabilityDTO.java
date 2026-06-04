package com.parking.dto;

import com.parking.domain.ParkingSlot;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SlotAvailabilityDTO {

    private Long slotId;
    private String slotCode;
    private Integer floorNumber;
    private ParkingSlot.VehicleType vehicleType;
    private ParkingSlot.SlotStatus status;
}
