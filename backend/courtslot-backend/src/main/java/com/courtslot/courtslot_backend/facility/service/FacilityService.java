package com.courtslot.courtslot_backend.facility.service;

import com.courtslot.courtslot_backend.facility.dto.request.FacilityChangeStatusRequest;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityHoursRequest;
import com.courtslot.courtslot_backend.facility.dto.response.FacilityHoursResponse;
import com.courtslot.courtslot_backend.facility.dto.response.FacilityResponse;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityUpdateRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface FacilityService {
    UUID createFacility(FacilityRequest request, UUID ownerId);

    Page<FacilityResponse> getActiveFacilities(Pageable pageable, UUID viewerId);

    FacilityResponse updateFacility(UUID id, FacilityUpdateRequest request, UUID ownerId);

    Page<FacilityResponse> getOwnFacilities(Pageable pageable, UUID ownerId);

    FacilityResponse getFacility(UUID id);

    void changeFacilityStatus(@Valid FacilityChangeStatusRequest request, UUID id, UUID ownerId);

    List<FacilityHoursResponse> getFacilityHours(UUID id);

    List<FacilityHoursResponse> replaceFacilityHours(UUID id, List<FacilityHoursRequest> request, UUID ownerId);
}
