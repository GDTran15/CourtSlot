package com.courtslot.courtslot_backend.court.dto.request;

import com.courtslot.courtslot_backend.court.PricePerHourValid;
import com.courtslot.courtslot_backend.court.model.SportType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;

public record CourtRequest (
        @NotBlank(message = "Please enter court name")
        @Size(max = 255, message = "Court name must not exceed 255 characters")
        String name,
        @NotNull(message = "Please enter court number")
        @Positive(message = "Court number must be greater than 0")
        Integer number,
        @NotNull(message = "Please choose a sport type")
        SportType sportType,
        @NotNull(message = "Please enter price per hours for court")
        @PricePerHourValid(message = "Price per hour must be greater than or equal to 0")
        @Digits(integer = 10, fraction = 2, message = "Price must have at most 10 integer digits and 2 decimal places")
        BigDecimal pricePerHour
){
}
