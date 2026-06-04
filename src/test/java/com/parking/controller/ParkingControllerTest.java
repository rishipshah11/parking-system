package com.parking.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.parking.domain.ParkingSlot;
import com.parking.dto.*;
import com.parking.exception.BookingNotFoundException;
import com.parking.exception.GlobalExceptionHandler;
import com.parking.exception.NoSlotAvailableException;
import com.parking.service.command.SlotAllocationService;
import com.parking.service.query.SlotQueryService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ParkingController.class)
@Import(GlobalExceptionHandler.class)
class ParkingControllerTest {

    @Autowired MockMvc mockMvc;

    @MockBean SlotAllocationService allocationService;
    @MockBean SlotQueryService      queryService;

    private final ObjectMapper mapper =
            new ObjectMapper().registerModule(new JavaTimeModule());

    // ── GET /floors/{floorNumber}/slots ──────────────────────

    @Test
    @DisplayName("GET /slots returns 200 with available slots")
    void getAvailableSlots_returns200() throws Exception {
        List<SlotAvailabilityDTO> slots = List.of(
                SlotAvailabilityDTO.builder()
                        .slotId(1L).slotCode("F1-FW-01")
                        .floorNumber(1)
                        .vehicleType(ParkingSlot.VehicleType.FOUR_WHEELER)
                        .status(ParkingSlot.SlotStatus.AVAILABLE)
                        .build()
        );
        when(queryService.getAvailableSlots(1)).thenReturn(slots);

        mockMvc.perform(get("/api/v1/parking/floors/1/slots"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].slotCode").value("F1-FW-01"));
    }

    // ── POST /slots/allocate ──────────────────────────────────

    @Test
    @DisplayName("POST /allocate returns 201 on success")
    void allocateSlot_returns201() throws Exception {
        BookingRequest request = BookingRequest.builder()
                .floorNumber(1)
                .vehicleType(ParkingSlot.VehicleType.FOUR_WHEELER)
                .vehicleNumber("MH12AB1234")
                .build();

        BookingResponse response = BookingResponse.builder()
                .bookingId("booking-uuid-001")
                .slotCode("F1-FW-01")
                .floorNumber(1)
                .vehicleNumber("MH12AB1234")
                .vehicleType(ParkingSlot.VehicleType.FOUR_WHEELER)
                .entryTime(LocalDateTime.now())
                .ratePerHour(new BigDecimal("50"))
                .status("ACTIVE")
                .message("Slot allocated successfully")
                .build();

        when(allocationService.allocateSlot(any(BookingRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/parking/slots/allocate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Idempotency-Key", "idem-key-123")
                        .content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.bookingId").value("booking-uuid-001"))
                .andExpect(jsonPath("$.data.slotCode").value("F1-FW-01"));
    }

    @Test
    @DisplayName("POST /allocate returns 409 when no slot available")
    void allocateSlot_returns409_whenNoSlot() throws Exception {
        BookingRequest request = BookingRequest.builder()
                .floorNumber(1)
                .vehicleType(ParkingSlot.VehicleType.FOUR_WHEELER)
                .vehicleNumber("MH12AB1234")
                .build();

        when(allocationService.allocateSlot(any()))
                .thenThrow(new NoSlotAvailableException("No FOUR_WHEELER slot on floor 1"));

        mockMvc.perform(post("/api/v1/parking/slots/allocate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Idempotency-Key", "idem-key-456")
                        .content(mapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /allocate returns 400 on invalid vehicle number")
    void allocateSlot_returns400_invalidVehicleNumber() throws Exception {
        BookingRequest request = BookingRequest.builder()
                .floorNumber(1)
                .vehicleType(ParkingSlot.VehicleType.FOUR_WHEELER)
                .vehicleNumber("invalid!")  // bad format
                .build();

        mockMvc.perform(post("/api/v1/parking/slots/allocate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Idempotency-Key", "idem-key-789")
                        .content(mapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    // ── POST /bookings/{id}/release ───────────────────────────

    @Test
    @DisplayName("POST /release returns 200 on success")
    void releaseSlot_returns200() throws Exception {
        ReleaseResponse response = ReleaseResponse.builder()
                .bookingId("booking-uuid-001")
                .slotCode("F1-FW-01")
                .vehicleNumber("MH12AB1234")
                .hoursParked(new BigDecimal("2"))
                .baseAmount(new BigDecimal("100.00"))
                .taxAmount(new BigDecimal("18.00"))
                .totalAmount(new BigDecimal("118.00"))
                .paymentStatus("COMPLETED")
                .status("COMPLETED")
                .message("Vehicle exited. Charged: ₹118.00")
                .build();

        when(allocationService.releaseSlot("booking-uuid-001")).thenReturn(response);

        mockMvc.perform(post("/api/v1/parking/bookings/booking-uuid-001/release"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalAmount").value(118.00))
                .andExpect(jsonPath("$.data.paymentStatus").value("COMPLETED"));
    }

    // ── GET /bookings/{id} ────────────────────────────────────

    @Test
    @DisplayName("GET /bookings/{id} returns 200 with details")
    void getBookingDetails_returns200() throws Exception {
        BookingDetailDTO detail = BookingDetailDTO.builder()
                .bookingId("booking-uuid-001")
                .slotCode("F1-FW-01")
                .vehicleNumber("MH12AB1234")
                .build();

        when(queryService.getBookingDetails("booking-uuid-001")).thenReturn(detail);

        mockMvc.perform(get("/api/v1/parking/bookings/booking-uuid-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bookingId").value("booking-uuid-001"));
    }

    @Test
    @DisplayName("GET /bookings/{id} returns 404 when not found")
    void getBookingDetails_returns404() throws Exception {
        when(queryService.getBookingDetails("bad-id"))
                .thenThrow(new BookingNotFoundException("bad-id"));

        mockMvc.perform(get("/api/v1/parking/bookings/bad-id"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    // ── DELETE /bookings/{id} ─────────────────────────────────

    @Test
    @DisplayName("DELETE /bookings/{id} returns 200 on cancel")
    void cancelBooking_returns200() throws Exception {
        doNothing().when(allocationService).cancelBooking("booking-uuid-001");

        mockMvc.perform(delete("/api/v1/parking/bookings/booking-uuid-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Booking cancelled successfully"));
    }
}
