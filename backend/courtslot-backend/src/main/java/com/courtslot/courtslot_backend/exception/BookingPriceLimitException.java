package com.courtslot.courtslot_backend.exception;

public class BookingPriceLimitException extends RuntimeException {
    public BookingPriceLimitException(String message) {
        super(message);
    }
}
