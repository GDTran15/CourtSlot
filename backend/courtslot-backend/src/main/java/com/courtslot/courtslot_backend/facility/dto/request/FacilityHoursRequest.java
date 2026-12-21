package com.courtslot.courtslot_backend.facility.dto.request;

import com.courtslot.courtslot_backend.jackson.StrictLocalTimeDeserialize;
import com.courtslot.courtslot_backend.jackson.StrictWeekdayDeserialize;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.time.LocalTime;

public record FacilityHoursRequest(
        @NotNull @Min(1) @Max(7) @JsonDeserialize(using = StrictWeekdayDeserialize.class)
        Short dayOfWeek,
        @NotNull @JsonDeserialize(using = StrictLocalTimeDeserialize.class)
        LocalTime opensAt,
        @NotNull @JsonDeserialize(using = StrictLocalTimeDeserialize.class)
        LocalTime closesAt
) {

}
