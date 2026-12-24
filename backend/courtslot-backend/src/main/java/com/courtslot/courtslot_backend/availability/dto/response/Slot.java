package com.courtslot.courtslot_backend.availability.dto.response;

import java.time.Instant;

public record Slot(
        Instant startsAt,
        Instant endsAt,
        boolean available
) {
}

