package com.courtslot.courtslot_backend.exception;

public class FacilityTimezoneChangeNotAllowedException extends RuntimeException {
    public FacilityTimezoneChangeNotAllowedException(String message) {
        super(message);
    }
}
