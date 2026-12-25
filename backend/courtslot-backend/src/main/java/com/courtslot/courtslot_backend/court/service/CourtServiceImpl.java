package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import com.courtslot.courtslot_backend.booking.repo.BookingItemRepository;
import com.courtslot.courtslot_backend.booking.repo.BookingRepository;
import com.courtslot.courtslot_backend.court.dto.request.CourtChangeStatusRequest;
import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import com.courtslot.courtslot_backend.court.dto.response.CourtResponse;
import com.courtslot.courtslot_backend.court.dto.response.OwnerCourtResponse;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.model.CourtStatus;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.CourtInactiveException;
import com.courtslot.courtslot_backend.exception.CourtDeactivationNotAllowedException;
import com.courtslot.courtslot_backend.exception.FacilityInactiveException;
import com.courtslot.courtslot_backend.exception.ResourceAlreadyExistedException;
import com.courtslot.courtslot_backend.exception.ResourceNotFoundException;
import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;



@Service
@RequiredArgsConstructor
public class CourtServiceImpl implements CourtService{

    private final FacilityRepository facilityRepository;

    private final CourtRepository courtRepository;

    private final CourtMapper courtMapper;

    private final BookingRepository bookingRepository;

    private final BookingItemRepository bookingItemRepository;

    private final Clock clock;

    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public CourtResponse updateCourt(CourtRequest request, UUID ownerId, UUID id) {
        UUID facilityId = courtRepository.findFacilityIdById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Court not found"));
        Facility facility = facilityRepository.findByIdForUpdate(facilityId)
                                              .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the owner of this court can update it");
        }
        Court court = courtRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Court not found"));
        if (!court.getFacility().getId().equals(facilityId)) {
            throw new AccessDeniedException("Court facility has changed");
        }
        if (courtRepository.existsByNumberAndFacility_IdAndIdNot(request.number(), facilityId, id)) {
            throw new ResourceAlreadyExistedException("A court with this number already exists in the facility");
        }
        court.setName(request.name());
        court.setNumber(request.number());
        court.setSportType(request.sportType());
        court.setPricePerHour(request.pricePerHour());
        courtRepository.flush();
        return courtMapper.toResponse(court);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('OWNER')")
    public List<OwnerCourtResponse> findOwnerCourts(UUID facilityId, UUID ownerId) {
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the owner can manage these courts");
        }
        return courtRepository.findAllByFacility_IdOrderByNumberAsc(facilityId).stream()
                .map(court -> new OwnerCourtResponse(
                        court.getId(), court.getName(), court.getNumber(), court.getSportType(),
                        court.getPricePerHour(), court.getStatus())).toList();
    }

    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public CourtResponse changeStatus(CourtChangeStatusRequest request, UUID id, UUID ownerId) {
        UUID facilityId = courtRepository.findFacilityIdById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Court " + id + " not found"));
        Facility facility = facilityRepository.findByIdForUpdate(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the owner of this court can change its status");
        }
        Court court = courtRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Court " + id + " not found"));
        if (!court.getFacility().getId().equals(facilityId)) {
            throw new AccessDeniedException("Court facility has changed");
        }

        if (request.status() == CourtStatus.INACTIVE
                && bookingItemRepository.existsUnfinishedBookingByCourt(id, BookingStatus.CONFIRMED, clock.instant())) {
            throw new CourtDeactivationNotAllowedException(
                    "Cannot deactivate a court with confirmed bookings that have not ended");
        }
        if (court.getStatus() != request.status()) {
            court.setStatus(request.status());
            courtRepository.flush();
        }
        return courtMapper.toResponse(court);
    }


    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public UUID createCourt(CourtRequest courtRequest, UUID ownerId, UUID facilityId) {
        var facility = facilityRepository.findByIdForUpdate(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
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
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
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
                .orElseThrow(() -> new ResourceNotFoundException("Court not found"));
        if (court.getStatus() != CourtStatus.ACTIVE || court.getFacility().getStatus() != FacilityStatus.ACTIVE) {
            throw new CourtInactiveException("Court in active");
        }
        return courtMapper.toResponse(court);
    }
}
