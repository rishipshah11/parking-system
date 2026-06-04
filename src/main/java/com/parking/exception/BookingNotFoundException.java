package com.parking.exception;

public class BookingNotFoundException extends RuntimeException {
    public BookingNotFoundException(String bookingId) {
        super("Booking not found or already completed: " + bookingId);
    }
}
