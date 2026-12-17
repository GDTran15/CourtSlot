package com.courtslot.courtslot_backend.court;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.math.BigDecimal;

public class PricePerHourValidator implements ConstraintValidator<PricePerHourValid, BigDecimal> {

    @Override
    public boolean isValid(BigDecimal value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }

        return value.compareTo(BigDecimal.ZERO) >= 0;
    }
}
