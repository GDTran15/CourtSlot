package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.court.dto.request.BlackoutRequest;

import java.util.UUID;

public interface BlackoutService {


    UUID createBlackout(UUID courtId, UUID ownerId, BlackoutRequest request);
}
