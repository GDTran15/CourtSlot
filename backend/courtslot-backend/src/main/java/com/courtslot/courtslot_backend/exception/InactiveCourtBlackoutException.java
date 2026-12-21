package com.courtslot.courtslot_backend.exception;

public class InactiveCourtBlackoutException extends RuntimeException {
    public InactiveCourtBlackoutException(String message) {
        super(message);
    }
}
