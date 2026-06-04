package com.parking.exception;

public class SlotLockException extends RuntimeException {
    public SlotLockException(String message) {
        super(message);
    }
}
