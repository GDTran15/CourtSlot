package com.courtslot.courtslot_backend.availability.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AvailabilityResponse(
        UUID facilityId,
        LocalDate date,
        String timezone,
        Instant opensAt,
        Instant closesAt,
        List<CourtTimeAvailability> courts
) {
}
