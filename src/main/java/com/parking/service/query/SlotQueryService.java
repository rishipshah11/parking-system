package com.parking.service.query;

import com.parking.dto.BookingDetailDTO;
import com.parking.dto.FloorSummaryDTO;
import com.parking.dto.SlotAvailabilityDTO;
import com.parking.dto.SlotCountDTO;
import com.parking.domain.ParkingSlot;
import com.parking.exception.BookingNotFoundException;
import com.parking.repository.read.BookingReadRepository;
import com.parking.repository.read.SlotReadRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * =========================================================
 * SYSTEM DESIGN — Query Side (CQRS)
 * =========================================================
 * All reads use the read replica (via ReadTransactionManager).
 * Results are cached in Redis with per-cache TTLs.
 *
 * Cache eviction is triggered in SlotAllocationService after writes.
 *
 * Cache key strategy:
 *   slotAvailability::floor-{n}     30s TTL
 *   floorSummary::summary            60s TTL
 *   slotCount::{type}-{floor}       15s TTL
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "readTransactionManager")
public class SlotQueryService {

    private final SlotReadRepository    slotReadRepo;
    private final BookingReadRepository bookingReadRepo;

    // Cache HIT  → returns instantly from Redis, zero DB load
    // Cache MISS → hits read replica, stores result in Redis
    @Cacheable(value = "slotAvailability", key = "'floor-' + #floorNumber")
    public List<SlotAvailabilityDTO> getAvailableSlots(Integer floorNumber) {
        log.debug("Cache MISS — querying read replica: floor={}", floorNumber);
        return slotReadRepo.findAvailableSlots(floorNumber);
    }

    @Cacheable(value = "floorSummary", key = "'summary'")
    public List<FloorSummaryDTO> getParkingLotSummary() {
        log.debug("Cache MISS — querying floor summary from read replica");
        return slotReadRepo.getFloorSummary();
    }

    @Cacheable(value = "slotCount", key = "#vehicleType + '-' + #floorNumber")
    public SlotCountDTO getAvailableCount(String vehicleType, Integer floorNumber) {
        long count = slotReadRepo.countAvailable(vehicleType, floorNumber);
        return SlotCountDTO.builder()
                .floorNumber(floorNumber)
                .vehicleType(ParkingSlot.VehicleType.valueOf(vehicleType))
                .availableCount(count)
                .build();
    }

    // Booking details — real-time, never cached
    public BookingDetailDTO getBookingDetails(String bookingId) {
        return bookingReadRepo.findBookingDetail(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
    }
}
