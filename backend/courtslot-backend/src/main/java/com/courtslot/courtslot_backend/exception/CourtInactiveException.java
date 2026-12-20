package com.courtslot.courtslot_backend.exception;

public class CourtInactiveException extends RuntimeException {
    public CourtInactiveException(String message) {
        super(message);
    }
}
