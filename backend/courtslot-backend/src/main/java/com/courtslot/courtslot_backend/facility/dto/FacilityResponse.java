package com.courtslot.courtslot_backend.facility.dto;

import java.time.Instant;
import java.util.UUID;

public record FacilityResponse(
        UUID id,
        String name,
        String address,
        String area,
        Instant createdAt,
        String timezone,
        boolean canEdit
) {
}
