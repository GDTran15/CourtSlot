package com.courtslot.courtslot_backend.facility.service;

import com.courtslot.courtslot_backend.facility.dto.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.FacilityResponse;
import com.courtslot.courtslot_backend.facility.dto.FacilityUpdateRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import java.util.UUID;

public interface FacilityService {
    UUID createFacility(FacilityRequest request, UUID ownerId);

    Page<FacilityResponse> getActiveFacilities(Pageable pageable, UUID viewerId);

    FacilityResponse updateFacility(UUID id, FacilityUpdateRequest request, UUID ownerId);

    Page<FacilityResponse> getOwnFacilities(Pageable pageable, UUID ownerId);

    FacilityResponse getFacility(UUID id);
}
