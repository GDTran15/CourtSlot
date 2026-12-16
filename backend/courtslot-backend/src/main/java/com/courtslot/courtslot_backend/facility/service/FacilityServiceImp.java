package com.courtslot.courtslot_backend.facility.service;

import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import com.courtslot.courtslot_backend.booking.repo.BookingRepository;
import com.courtslot.courtslot_backend.court.repo.CourtBlackoutRepository;
import com.courtslot.courtslot_backend.exception.FacilityInactiveException;
import com.courtslot.courtslot_backend.exception.FacilityUnableToInactiveException;
import com.courtslot.courtslot_backend.exception.ResourceAlreadyExistedException;
import com.courtslot.courtslot_backend.facility.FacilityMapper;
import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityChangeStatusRequest;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.response.FacilityResponse;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityUpdateRequest;

import java.time.Clock;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FacilityServiceImp implements FacilityService{

    private final FacilityMapper facilityMapper;
    private final FacilityRepository facilityRepository;
    private final AppUserRepository appUserRepository;
    private final BookingRepository bookingRepository;
    private final CourtBlackoutRepository blackoutRepository;
    private final Clock clock;

    @Override
    @PreAuthorize("hasRole('OWNER')")
    public UUID createFacility(FacilityRequest request, UUID ownerId) {
        if (facilityRepository.existsByNameAndAddress(request.name(),request.address())) {
            throw new ResourceAlreadyExistedException(request.name() + " facility name has existed at address " + request.address());
        }

        Facility facility = facilityMapper.toFacility(request);
        facility.setOwner(appUserRepository.getReferenceById(ownerId));
        facilityRepository.save(facility);
        return facility.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<FacilityResponse> getActiveFacilities(Pageable pageable, UUID viewerId) {
        return facilityRepository.findAllByStatus(FacilityStatus.ACTIVE,pageable)
                                 .map(facility -> facilityMapper.toFacilityResponse(facility, viewerId));
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('OWNER')")
    public Page<FacilityResponse> getOwnFacilities(Pageable pageable, UUID ownerId){
        return facilityRepository.findAllByOwner(appUserRepository.getReferenceById(ownerId), pageable).map(
                facility -> facilityMapper.toFacilityResponse(facility,ownerId)
        );
    }

    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public FacilityResponse updateFacility(UUID id, FacilityUpdateRequest request, UUID ownerId) {
        Facility facility = facilityRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Facility not found"));
        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the facility owner can update this facility");
        }
        if (request.getName() != null) facility.setName(request.getName());
        if (request.getAddress() != null) facility.setAddress(request.getAddress());
        if (request.getArea() != null) facility.setArea(request.getArea());
        if (request.getTimezone() != null && !request.getTimezone().equals(facility.getTimezone())) {
            if (bookingRepository.existsByCourt_Facility_Id(id) || blackoutRepository.existsByCourt_Facility_Id(id)) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                        "Facility timezone cannot change after booking or blackout history exists");
            }
            facility.setTimezone(request.getTimezone());
        }
        facilityRepository.flush();
        return facilityMapper.toFacilityResponse(facility, ownerId);
    }

    @Override
    public FacilityResponse getFacility(UUID id) {

        Facility facility = facilityRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Facility not found"));

        if (facility.getStatus() == FacilityStatus.INACTIVE){
            throw new FacilityInactiveException(facility.getName() + " facility in active");
        }

        return facilityMapper.toFacilityResponse(facility,null);
    }

    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public void changeFacilityStatus(FacilityChangeStatusRequest request, UUID id, UUID ownerId) {
        Facility facility = facilityRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Facility not found"));

        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the facility owner can change this facility's status");
        }

        if (request.status() == FacilityStatus.INACTIVE
                && bookingRepository.existsUnfinishedBookingByFacility(id, BookingStatus.CONFIRMED, clock.instant())) {
            throw new FacilityUnableToInactiveException("There are currently CONFIRMED bookings");
        }

        facility.setStatus(request.status());
    }


}
