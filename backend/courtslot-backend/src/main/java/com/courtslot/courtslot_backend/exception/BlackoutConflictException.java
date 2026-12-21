package com.courtslot.courtslot_backend.exception;

public class BlackoutConflictException extends RuntimeException {
    public BlackoutConflictException(String message) {
        super(message);
    }
}
