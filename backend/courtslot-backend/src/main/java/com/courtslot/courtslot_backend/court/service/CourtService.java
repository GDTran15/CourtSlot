package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import jakarta.validation.Valid;

import java.util.UUID;

public interface CourtService {
    UUID createCourt(@Valid CourtRequest courtRequest, UUID ownerId, UUID facilityId);
}
