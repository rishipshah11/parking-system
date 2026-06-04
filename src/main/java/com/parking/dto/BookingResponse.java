package com.parking.dto;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.parking.domain.ParkingSlot;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingResponse {

    private String bookingId;
    private String slotCode;
    private Integer floorNumber;
    private String vehicleNumber;
    private ParkingSlot.VehicleType vehicleType;
    private LocalDateTime entryTime;
    private BigDecimal ratePerHour;
    private String status;
    private String message;

    private static final ObjectMapper MAPPER =
        new ObjectMapper().registerModule(new JavaTimeModule());

    public String toJson() {
        try {
            return MAPPER.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Serialization failed", e);
        }
    }

    public static BookingResponse fromJson(String json) {
        try {
            return MAPPER.readValue(json, BookingResponse.class);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Deserialization failed", e);
        }
    }
}
