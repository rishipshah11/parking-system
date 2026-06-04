package com.parking.repository.read;

import com.parking.domain.Booking;
import com.parking.dto.BookingDetailDTO;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * SYSTEM DESIGN — CQRS Read-Side Booking Repository
 * Points to read replica. Used only by SlotQueryService.
 */
@Repository
public interface BookingReadRepository extends JpaRepository<Booking, String> {

    @Query("""
        SELECT new com.parking.dto.BookingDetailDTO(
            b.id, s.slotCode, s.floorNumber,
            b.vehicleNumber, b.vehicleType,
            b.entryTime, b.exitTime,
            b.hoursParked, b.baseAmount, b.taxAmount, b.totalAmount,
            b.status, b.paymentStatus)
        FROM Booking b JOIN b.slot s
        WHERE b.id = :bookingId
    """)
    Optional<BookingDetailDTO> findBookingDetail(@Param("bookingId") String bookingId);
}
