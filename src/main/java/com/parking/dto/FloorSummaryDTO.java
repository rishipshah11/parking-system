package com.parking.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FloorSummaryDTO {

    private Integer floorNumber;
    private long totalSlots;
    private long availableSlots;
    private long occupiedSlots;
    private long twoWheelerAvailable;
    private long fourWheelerAvailable;
    private long evAvailable;
}
