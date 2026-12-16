package com.courtslot.courtslot_backend.facility.dto.request;

import com.courtslot.courtslot_backend.facility.FacilityStatus;
import jakarta.validation.constraints.NotNull;

public record FacilityChangeStatusRequest(
        @NotNull(message = "Facility status is required")
        FacilityStatus status
){
}
