package com.courtslot.courtslot_backend.court.dto.response;

import com.courtslot.courtslot_backend.court.model.CourtStatus;
import com.courtslot.courtslot_backend.court.model.SportType;
import java.math.BigDecimal;
import java.util.UUID;

public record OwnerCourtResponse(
        UUID id,
        String name,
        Integer number,
        SportType sportType,
        BigDecimal pricePerHour,
        CourtStatus status)
{}
