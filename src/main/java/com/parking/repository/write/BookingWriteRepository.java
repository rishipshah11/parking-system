package com.parking.repository.write;

import com.parking.domain.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Write-side booking repository — Primary PostgreSQL.
 */
@Repository
public interface BookingWriteRepository extends JpaRepository<Booking, String> {

    @Query("""
        SELECT b FROM Booking b
        JOIN FETCH b.slot s
        WHERE b.id = :bookingId
          AND b.status = 'ACTIVE'
    """)
    Optional<Booking> findActiveBookingById(@Param("bookingId") String bookingId);
}
