package com.courtslot.courtslot_backend.booking.validation;

import com.courtslot.courtslot_backend.booking.dto.request.BookingItemRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.ValidatorContext;

public class TimeRangeValidator implements ConstraintValidator<ValidTimeRange, BookingItemRequest> {
    @Override
    public boolean isValid(BookingItemRequest value, ConstraintValidatorContext context) {
        if (value == null || value.startsAt() == null || value.endsAt() == null){
            return true;
        }

        return value.startsAt().isBefore(value.endsAt());
    }
}
