package com.courtslot.courtslot_backend.facility.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalTime;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record FacilityHoursResponse (
        LocalTime opensAt,
        LocalTime closesAt,
        boolean open,
        short dayOfWeek
) {
}
