package com.courtslot.courtslot_backend.schedule;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

public final class FacilityTimeResolver {

    private FacilityTimeResolver() {}

    //handle the daylightsaving
    public static Optional<Instant> resolve(LocalDateTime local, ZoneId zone) {
        var offsets = zone.getRules().getValidOffsets(local);
        return offsets.size() == 1 ? Optional.of(local.toInstant(offsets.getFirst())) : Optional.empty();
    }
}
