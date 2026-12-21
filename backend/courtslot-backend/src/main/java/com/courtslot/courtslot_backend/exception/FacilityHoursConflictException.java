package com.courtslot.courtslot_backend.exception;

public class FacilityHoursConflictException extends RuntimeException {
    public FacilityHoursConflictException() {
        super("The proposed hours would invalidate an unfinished confirmed booking");
    }
}
