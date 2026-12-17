package com.courtslot.courtslot_backend.court.dto.request;

import com.courtslot.courtslot_backend.court.model.SportType;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

public record CourtRequest (
        @NotBlank(message = "Please enter ")
        String name,

        Integer number,

        SportType sportType,

        BigDecimal pricePerHour
){
}
