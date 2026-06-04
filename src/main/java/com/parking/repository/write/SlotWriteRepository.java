package com.parking.repository.write;

import com.parking.domain.ParkingSlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Write-side repository — Primary PostgreSQL.
 * Used only by SlotAllocationService (command side).
 */
@Repository
public interface SlotWriteRepository extends JpaRepository<ParkingSlot, Long> {

    /**
     * Finds the first available slot by floor + vehicle type.
     * Uses DB index: idx_slot_floor_vehicle for O(log n) lookup.
     */
    @Query("""
        SELECT s FROM ParkingSlot s
        WHERE s.floorNumber = :floorNumber
          AND s.vehicleType = :vehicleType
          AND s.status = 'AVAILABLE'
        ORDER BY s.slotCode ASC
        LIMIT 1
    """)
    Optional<ParkingSlot> findFirstAvailableSlot(
            @Param("floorNumber") Integer floorNumber,
            @Param("vehicleType") ParkingSlot.VehicleType vehicleType);
}
