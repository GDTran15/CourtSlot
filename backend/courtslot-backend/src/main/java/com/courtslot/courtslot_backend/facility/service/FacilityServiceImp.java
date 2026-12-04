package com.courtslot.courtslot_backend.facility.service;

import com.courtslot.courtslot_backend.exception.ResourceAlreadyExistedException;
import com.courtslot.courtslot_backend.facility.FacilityMapper;
import com.courtslot.courtslot_backend.facility.dto.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.FacilityResponse;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FacilityServiceImp implements FacilityService{

    private final FacilityMapper facilityMapper;
    private final FacilityRepository facilityRepository;
    private final AppUserRepository appUserRepository;

    @Override
    @PreAuthorize(value = "ROLE_OWNER")
    public UUID createFacility(FacilityRequest request, UUID ownerId) {
        if (facilityRepository.existsByNameAndAddress(request.name(),request.address())){
            throw new ResourceAlreadyExistedException(request.name() + " facility name has existed at address " + request.address());
        }

        Facility facility = facilityMapper.toFacility(request);
        facility.setOwner(appUserRepository.getReferenceById(ownerId));
        facilityRepository.save(facility);
        return facility.getId();
    }

    @Override
    public Page<FacilityResponse> getFacilities(Pageable pageable) {
        return facilityRepository.findAll(pageable).map(facilityMapper::toFacilityResponse);
    }


}
