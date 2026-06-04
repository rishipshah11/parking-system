package com.parking.controller;

import com.parking.dto.*;
import com.parking.service.command.SlotAllocationService;
import com.parking.service.query.SlotQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST Controller — all system design layers are transparent here.
 *
 *  Rate limiting   → RateLimitingFilter   (before this layer)
 *  Caching         → SlotQueryService     (@Cacheable)
 *  Dist. Lock      → SlotAllocationService (Redisson)
 *  Circuit Breaker → SlotAllocationService (@CircuitBreaker)
 *  Kafka Events    → SlotAllocationService (ParkingEventPublisher)
 *
 * Swagger UI: http://localhost:8080/swagger-ui.html
 */
@RestController
@RequestMapping("/api/v1/parking")
@RequiredArgsConstructor
@Tag(name = "Parking Management", description = "Slot allocation and availability APIs")
public class ParkingController {

    private final SlotAllocationService allocationService;  // Command side
    private final SlotQueryService      queryService;       // Query side (CQRS)

    // ─────────────────────────────────────────────────────────
    // READ ENDPOINTS — Cache-backed (Redis, 15–60s TTL)
    // ─────────────────────────────────────────────────────────

    @GetMapping("/floors/{floorNumber}/slots")
    @Operation(summary = "Get available slots on a floor",
               description = "Cached in Redis for 30s. Returns all AVAILABLE slots by floor.")
    public ResponseEntity<ApiResponse<List<SlotAvailabilityDTO>>> getAvailableSlots(
            @PathVariable @Parameter(description = "Floor number (1–10)") Integer floorNumber) {

        List<SlotAvailabilityDTO> slots = queryService.getAvailableSlots(floorNumber);
        return ResponseEntity.ok(ApiResponse.success(slots,
                slots.size() + " available slots on floor " + floorNumber));
    }

    @GetMapping("/summary")
    @Operation(summary = "Get full parking lot summary",
               description = "Cached in Redis for 60s. Shows available/occupied counts per floor and vehicle type.")
    public ResponseEntity<ApiResponse<List<FloorSummaryDTO>>> getParkingLotSummary() {
        return ResponseEntity.ok(ApiResponse.success(queryService.getParkingLotSummary()));
    }

    @GetMapping("/slots/count")
    @Operation(summary = "Count available slots by vehicle type",
               description = "Cached in Redis for 15s.")
    public ResponseEntity<ApiResponse<SlotCountDTO>> getAvailableCount(
            @RequestParam String  vehicleType,
            @RequestParam Integer floorNumber) {

        return ResponseEntity.ok(
                ApiResponse.success(queryService.getAvailableCount(vehicleType, floorNumber)));
    }

    // ─────────────────────────────────────────────────────────
    // WRITE ENDPOINTS — Command side (CQRS)
    // ─────────────────────────────────────────────────────────

    /**
     * Allocate a parking slot.
     *
     * Rate-limited:  10 req/min per IP
     * Idempotent:    same X-Idempotency-Key returns same response
     * Dist. Locked:  Redisson prevents double-booking
     * Cache evicted: slot availability cache cleared after booking
     * Kafka event:   parking.slot.booked published asynchronously
     *
     * Header: X-Idempotency-Key — UUID from client (required for safe retries)
     */
    @PostMapping("/slots/allocate")
    @Operation(summary = "Allocate a parking slot",
               description = "Rate-limited to 10/min. Requires X-Idempotency-Key header.")
    public ResponseEntity<ApiResponse<BookingResponse>> allocateSlot(
            @Valid @RequestBody BookingRequest request,
            @RequestHeader(value = "X-Idempotency-Key", required = false,
                           defaultValue = "") String idempotencyKey) {

        if (idempotencyKey.isBlank()) {
            idempotencyKey = java.util.UUID.randomUUID().toString();
        }
        request.setIdempotencyKey(idempotencyKey);

        BookingResponse response = allocationService.allocateSlot(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, response.getMessage()));
    }

    /**
     * Release a slot and compute final charges.
     *
     * Circuit Breaker: if payment service is down, slot is released
     *                  and payment queued for async retry via Kafka.
     * Cache evicted:   availability cache refreshed after release.
     * Kafka event:     parking.slot.released published.
     */
    @PostMapping("/bookings/{bookingId}/release")
    @Operation(summary = "Release a parking slot and compute charges")
    public ResponseEntity<ApiResponse<ReleaseResponse>> releaseSlot(
            @PathVariable String bookingId) {

        ReleaseResponse response = allocationService.releaseSlot(bookingId);
        return ResponseEntity.ok(ApiResponse.success(response, response.getMessage()));
    }

    /**
     * Cancel an active booking.
     * Slot is immediately marked AVAILABLE and cache is cleared.
     */
    @DeleteMapping("/bookings/{bookingId}")
    @Operation(summary = "Cancel an active booking")
    public ResponseEntity<ApiResponse<Void>> cancelBooking(
            @PathVariable String bookingId) {

        allocationService.cancelBooking(bookingId);
        return ResponseEntity.ok(ApiResponse.success(null, "Booking cancelled successfully"));
    }

    /**
     * Get booking details — real-time, not cached.
     */
    @GetMapping("/bookings/{bookingId}")
    @Operation(summary = "Get booking details")
    public ResponseEntity<ApiResponse<BookingDetailDTO>> getBookingDetails(
            @PathVariable String bookingId) {

        return ResponseEntity.ok(
                ApiResponse.success(queryService.getBookingDetails(bookingId)));
    }
}
