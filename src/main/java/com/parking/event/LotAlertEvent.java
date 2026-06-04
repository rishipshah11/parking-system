package com.parking.event;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LotAlertEvent {

    private Integer floorNumber;
    private String vehicleType;
    private String alertType;     // LOT_FULL, LOW_AVAILABILITY
    private String message;
    private LocalDateTime occurredAt;
}
