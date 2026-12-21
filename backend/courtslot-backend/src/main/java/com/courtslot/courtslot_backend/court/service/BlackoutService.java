package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.court.dto.request.BlackoutRequest;
import com.courtslot.courtslot_backend.court.dto.response.BlackoutResponse;

import java.util.List;
import java.util.UUID;

public interface BlackoutService {


    UUID createBlackout(UUID courtId, UUID ownerId, BlackoutRequest request);

    List<BlackoutResponse> getBlackoutList(UUID courtId, UUID ownerId);

    void deleteBlackout(UUID courtId, UUID blackoutId, UUID ownerId);
}
