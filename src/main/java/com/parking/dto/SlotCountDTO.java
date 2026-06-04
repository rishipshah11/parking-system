package com.parking.dto;

import com.parking.domain.ParkingSlot;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SlotCountDTO {

    private Integer floorNumber;
    private ParkingSlot.VehicleType vehicleType;
    private long availableCount;
}
