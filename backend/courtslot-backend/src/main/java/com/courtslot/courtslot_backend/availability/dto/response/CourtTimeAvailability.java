package com.courtslot.courtslot_backend.availability.dto.response;

import java.util.List;
import java.util.UUID;

public record CourtTimeAvailability(
        UUID courtId,
        String courtName,
        int courtNumber,
        List<Slot> slots
) {
}
