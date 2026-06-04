package com.parking.repository.read;

import com.parking.domain.ParkingSlot;
import com.parking.dto.FloorSummaryDTO;
import com.parking.dto.SlotAvailabilityDTO;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * SYSTEM DESIGN — CQRS Read-Side Repository
 *
 * Points to the PostgreSQL read replica via ReadDataSource.
 * All queries are read-only projections — no full entity loading.
 * Results are cached by SlotQueryService (Redis, 30-60s TTL).
 */
@Repository
public interface SlotReadRepository extends JpaRepository<ParkingSlot, Long> {

    @Query("""
        SELECT new com.parking.dto.SlotAvailabilityDTO(
            s.id, s.slotCode, s.floorNumber, s.vehicleType, s.status)
        FROM ParkingSlot s
        WHERE s.floorNumber = :floorNumber
          AND s.status = 'AVAILABLE'
        ORDER BY s.slotCode
    """)
    List<SlotAvailabilityDTO> findAvailableSlots(@Param("floorNumber") Integer floorNumber);

    @Query("""
        SELECT new com.parking.dto.FloorSummaryDTO(
            s.floorNumber,
            COUNT(s),
            SUM(CASE WHEN s.status = 'AVAILABLE' THEN 1L ELSE 0L END),
            SUM(CASE WHEN s.status = 'OCCUPIED'  THEN 1L ELSE 0L END),
            SUM(CASE WHEN s.status = 'AVAILABLE' AND s.vehicleType = 'TWO_WHEELER'  THEN 1L ELSE 0L END),
            SUM(CASE WHEN s.status = 'AVAILABLE' AND s.vehicleType = 'FOUR_WHEELER' THEN 1L ELSE 0L END),
            SUM(CASE WHEN s.status = 'AVAILABLE' AND s.vehicleType = 'EV'           THEN 1L ELSE 0L END))
        FROM ParkingSlot s
        GROUP BY s.floorNumber
        ORDER BY s.floorNumber
    """)
    List<FloorSummaryDTO> getFloorSummary();

    @Query("""
        SELECT COUNT(s) FROM ParkingSlot s
        WHERE s.floorNumber = :floorNumber
          AND CAST(s.vehicleType AS string) = :vehicleType
          AND s.status = 'AVAILABLE'
    """)
    long countAvailable(@Param("vehicleType") String vehicleType,
                        @Param("floorNumber") Integer floorNumber);
}
