package com.courtslot.courtslot_backend.exception;

public class CourtDeactivationNotAllowedException extends RuntimeException {
    public CourtDeactivationNotAllowedException(String message) {
        super(message);
    }
}
