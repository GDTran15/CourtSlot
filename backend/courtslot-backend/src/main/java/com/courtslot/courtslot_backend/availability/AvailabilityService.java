package com.courtslot.courtslot_backend.availability;

import com.courtslot.courtslot_backend.availability.dto.response.AvailabilityResponse;

import java.time.LocalDate;
import java.util.UUID;

public interface AvailabilityService {
    AvailabilityResponse getFacilityAvailability(LocalDate date, UUID facilityId);
}
