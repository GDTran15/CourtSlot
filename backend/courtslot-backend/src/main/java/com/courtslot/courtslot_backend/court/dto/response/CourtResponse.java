package com.courtslot.courtslot_backend.court.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record CourtResponse(
        UUID id,
        String name,
        Integer number,
        BigDecimal price
) {
}
