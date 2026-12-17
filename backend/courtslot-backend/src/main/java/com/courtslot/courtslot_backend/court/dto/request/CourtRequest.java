package com.courtslot.courtslot_backend.court.dto.request;

import com.courtslot.courtslot_backend.court.PricePerHourValid;
import com.courtslot.courtslot_backend.court.model.SportType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CourtRequest (
        @NotBlank(message = "Please enter court name")
        String name,
        @NotNull(message = "Please enter court number")
        Integer number,
        @NotNull(message = "Please choose a sport type")
        SportType sportType,
        @NotNull(message = "Please enter price per hours for court")
        @PricePerHourValid(message = "Price per hours must be bigger than 0")
        BigDecimal pricePerHour
){
}
