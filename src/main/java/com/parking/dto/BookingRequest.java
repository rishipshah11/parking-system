package com.parking.dto;

import com.parking.domain.ParkingSlot;
import jakarta.validation.constraints.*;
import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingRequest {

    @NotNull(message = "Floor number is required")
    @Min(value = 1, message = "Floor number must be >= 1")
    @Max(value = 10, message = "Floor number must be <= 10")
    private Integer floorNumber;

    @NotNull(message = "Vehicle type is required")
    private ParkingSlot.VehicleType vehicleType;

    @NotBlank(message = "Vehicle number is required")
    @Pattern(
        regexp = "^[A-Z]{2}[0-9]{2}[A-Z]{1,2}[0-9]{4}$",
        message = "Invalid vehicle number. Format: MH12AB1234"
    )
    private String vehicleNumber;

    private LocalDateTime entryTime;

    // Set from X-Idempotency-Key header — not from request body
    private String idempotencyKey;
}
