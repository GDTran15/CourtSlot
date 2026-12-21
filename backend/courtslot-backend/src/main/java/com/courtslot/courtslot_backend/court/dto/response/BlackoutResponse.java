package com.courtslot.courtslot_backend.court.dto.response;

import java.time.Instant;
import java.util.UUID;

public record BlackoutResponse(
        UUID courtId,
        UUID blackoutId,
        Instant startsAt,
        Instant endsAt
) {
}
