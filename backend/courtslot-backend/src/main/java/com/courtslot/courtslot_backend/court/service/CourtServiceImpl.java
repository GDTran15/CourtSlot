package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import com.courtslot.courtslot_backend.court.dto.response.CourtResponse;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.model.CourtStatus;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.FacilityInactiveException;
import com.courtslot.courtslot_backend.exception.ResourceAlreadyExistedException;
import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;



@Service
@RequiredArgsConstructor
public class CourtServiceImpl implements CourtService{

    private final FacilityRepository facilityRepository;

    private final CourtRepository courtRepository;

    private final CourtMapper courtMapper;

    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public UUID createCourt(CourtRequest courtRequest, UUID ownerId, UUID facilityId) {
        // All court writers acquire the parent facility lock first.
        var facility = facilityRepository.findByIdForUpdate(facilityId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Facility not found"));
        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only owner of the facility can create court for it");
        }
        if (courtRepository.existsByNumberAndFacility_Id(courtRequest.number(),facilityId)){
            throw new ResourceAlreadyExistedException("Facility already had court number " + courtRequest.number());
        }

        Court court = courtMapper.toCourt(courtRequest);
        court.setFacility(facility);
        courtRepository.save(court);
        return court.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CourtResponse> findFacilityCourts(UUID facilityId) {
        var facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Facility not found"));
        if (facility.getStatus() != FacilityStatus.ACTIVE){
            throw new FacilityInactiveException("Facility is currently inactive");
        }

    return courtRepository.findAllByStatusAndFacility_Id(CourtStatus.ACTIVE,facilityId)
                          .stream().map(courtMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CourtResponse findCourt(UUID id) {
        var court = courtRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Court not found"));
        if (court.getStatus() != CourtStatus.ACTIVE || court.getFacility().getStatus() != FacilityStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Court not found");
        }
        return courtMapper.toResponse(court);
    }
}
