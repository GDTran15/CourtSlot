package com.courtslot.courtslot_backend.facility.service;

import com.courtslot.courtslot_backend.facility.dto.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.FacilityResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface FacilityService {
    UUID createFacility(FacilityRequest request, UUID ownerId);

    Page<FacilityResponse> getFacilities(Pageable pageable);


}
