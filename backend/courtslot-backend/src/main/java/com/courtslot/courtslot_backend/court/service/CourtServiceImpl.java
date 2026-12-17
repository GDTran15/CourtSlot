package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.ResourceAlreadyExistedException;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.UUID;



@Service
@RequiredArgsConstructor
public class CourtServiceImpl implements CourtService{

    private final FacilityRepository facilityRepository;

    private final CourtRepository courtRepository;

    private final CourtMapper courtMapper;

    @Override
    public UUID createCourt(CourtRequest courtRequest, UUID ownerId, UUID facilityId) {
        if (!facilityRepository.existsByIdAndOwner_Id(facilityId, ownerId)) {
            throw new AccessDeniedException("Only owner of the facility can create court for it");
        }
        if (courtRepository.existsByNumberAndFacility_Id(courtRequest.number(),facilityId)){
            throw new ResourceAlreadyExistedException("Facility already had court number " + courtRequest.number());
        }

        Court court = courtMapper.toCourt(courtRequest);
        court.setFacility(facilityRepository.getReferenceById(facilityId));
        courtRepository.save(court);
        return court.getId();
    }
}
