package com.courtslot.courtslot_backend.court.dto.request;

import com.courtslot.courtslot_backend.court.model.CourtStatus;
import jakarta.validation.constraints.NotNull;

public record CourtChangeStatusRequest(
        @NotNull(message = "Court status is required")
        CourtStatus status

) {
}
