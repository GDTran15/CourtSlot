package com.courtslot.courtslot_backend.facility.dto.request;

import com.courtslot.courtslot_backend.facility.validation.ValidTimezone;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FacilityRequest (
        @NotBlank
        @Size(max = 255)
        String name,
        @NotBlank
        @Size(max = 255)
        String address,
        @NotBlank
        @Size(max = 64)
        String area,
        @NotBlank
        @Size(max = 64)
        @ValidTimezone
        String timezone

){
}
