package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.court.dto.request.CourtChangeStatusRequest;
import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import com.courtslot.courtslot_backend.court.dto.response.CourtResponse;
import com.courtslot.courtslot_backend.court.dto.response.OwnerCourtResponse;
import jakarta.validation.Valid;

import java.util.List;
import java.util.UUID;

public interface CourtService {
    UUID createCourt(@Valid CourtRequest courtRequest, UUID ownerId, UUID facilityId);

    List<CourtResponse> findFacilityCourts(UUID facilityId);

    CourtResponse findCourt(UUID id);

    CourtResponse updateCourt(@Valid CourtRequest request, UUID ownerId, UUID id);

    List<OwnerCourtResponse> findOwnerCourts(UUID facilityId, UUID ownerId);

    CourtResponse changeStatus(@Valid CourtChangeStatusRequest request, UUID id, UUID ownerId);
}
