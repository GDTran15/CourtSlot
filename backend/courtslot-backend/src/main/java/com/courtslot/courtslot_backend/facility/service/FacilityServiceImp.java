package com.courtslot.courtslot_backend.facility.service;

import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import com.courtslot.courtslot_backend.booking.repo.BookingItemRepository;
import com.courtslot.courtslot_backend.booking.repo.BookingRepository;
import com.courtslot.courtslot_backend.court.repo.CourtBlackoutRepository;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.FacilityInactiveException;
import com.courtslot.courtslot_backend.exception.FacilityUnableToInactiveException;
import com.courtslot.courtslot_backend.exception.ResourceAlreadyExistedException;
import com.courtslot.courtslot_backend.exception.ResourceNotFoundException;
import com.courtslot.courtslot_backend.facility.FacilityMapper;
import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityChangeStatusRequest;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityHoursRequest;
import com.courtslot.courtslot_backend.facility.dto.response.FacilityHoursResponse;
import com.courtslot.courtslot_backend.facility.dto.response.FacilityResponse;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.model.FacilityHour;
import com.courtslot.courtslot_backend.facility.repo.FacilityHoursRepository;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.security.access.AccessDeniedException;
import com.courtslot.courtslot_backend.exception.FacilityTimezoneChangeNotAllowedException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FacilityServiceImp implements FacilityService{

    private final FacilityMapper facilityMapper;
    private final FacilityRepository facilityRepository;
    private final FacilityHoursRepository facilityHoursRepository;
    private final FacilityHoursRules facilityHoursRules;
    private final CourtRepository courtRepository;
    private final AppUserRepository appUserRepository;
    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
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
    public FacilityResponse updateFacility(UUID id, FacilityRequest request, UUID ownerId) {
        Facility facility = facilityRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the facility owner can update this facility");
        }
        if (StringUtils.hasText(request.name())) facility.setName(request.name());
        if (StringUtils.hasText(request.address())) facility.setAddress(request.address());
        if (StringUtils.hasText(request.area())) facility.setArea(request.area());
        if (StringUtils.hasText(request.timezone()) && !request.timezone().equals(facility.getTimezone())) {
            if (bookingItemRepository.existsByCourt_Facility_Id(id) || blackoutRepository.existsByCourt_Facility_Id(id)) {
                throw new FacilityTimezoneChangeNotAllowedException(
                        "Facility timezone cannot change after booking or blackout history exists");
            }
            facility.setTimezone(request.timezone());
        }
        facilityRepository.flush();
        return facilityMapper.toFacilityResponse(facility, ownerId);
    }

    @Override
    public FacilityResponse getFacility(UUID id) {

        Facility facility = facilityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));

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
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));

        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the facility owner can change this facility's status");
        }

        if (request.status() == FacilityStatus.INACTIVE
                && bookingItemRepository.existsUnfinishedBookingByFacility(id, BookingStatus.CONFIRMED, clock.instant())) {
            throw new FacilityUnableToInactiveException("There are currently CONFIRMED bookings");
        }

        facility.setStatus(request.status());
    }

    @Override
    // Keep the visibility check and hour query on the same PostgreSQL snapshot.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<FacilityHoursResponse> getFacilityHours(UUID id) {
        facilityRepository.findById(id)
                .filter(facility -> facility.getStatus() == FacilityStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));

        return hoursResponse(hoursByDay(id));
    }

    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public List<FacilityHoursResponse> replaceFacilityHours(UUID id, List<FacilityHoursRequest> request, UUID ownerId) {
        Map<Short, FacilityHoursRequest> proposed = facilityHoursRules.validate(request);
        //lock facility
        Facility facility = facilityRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the facility owner can replace its opening hours");
        }

        // The parent lock serializes scheduling writers and court creation before any court lock.
        for (UUID courtId : courtRepository.findIdsByFacilityId(id).stream().sorted().toList()) {
            courtRepository.findByIdForUpdate(courtId)
                    .orElseThrow(() -> new ResourceNotFoundException("Court not found"));
        }
        Instant now = clock.instant();
        Map<Short, FacilityHour> existing = hoursByDay(id);

        //protect booking
        facilityHoursRules.protectBookings(ZoneId.of(facility.getTimezone()),
                existing,
                proposed,
                bookingItemRepository.findUnfinishedIntervalsByFacility(id, BookingStatus.CONFIRMED, now));

        for (FacilityHour hours : List.copyOf(existing.values())) {
            if (!proposed.containsKey(hours.getDayOfWeek())) {
                facilityHoursRepository.delete(hours);
                existing.remove(hours.getDayOfWeek());
            }
        }
        for (FacilityHoursRequest day : proposed.values()) {
            FacilityHour hours = existing.get(day.dayOfWeek());
            if (hours == null) {
                hours = FacilityHour.builder().facility(facility).dayOfWeek(day.dayOfWeek())
                        .opensAt(day.opensAt()).closesAt(day.closesAt()).build();
                facilityHoursRepository.save(hours);
                existing.put(day.dayOfWeek(), hours);
            } else {
                if (!hours.getOpensAt().equals(day.opensAt())) hours.setOpensAt(day.opensAt());
                if (!hours.getClosesAt().equals(day.closesAt())) hours.setClosesAt(day.closesAt());
            }
        }
        facilityHoursRepository.flush();
        return hoursResponse(existing);
    }

    private Map<Short, FacilityHour> hoursByDay(UUID id) {
        Map<Short, FacilityHour> hoursByDay = new HashMap<>();
        for (FacilityHour hours : facilityHoursRepository.findAllByFacility_Id(id)) {
            hoursByDay.put(hours.getDayOfWeek(), hours);
        }
        return hoursByDay;
    }

    private List<FacilityHoursResponse> hoursResponse(Map<Short, FacilityHour> hoursByDay) {
        List<FacilityHoursResponse> week = new ArrayList<>(7);
        for (short day = 1; day <= 7; day++) {
            FacilityHour hours = hoursByDay.get(day);
            week.add(hours == null
                    ? new FacilityHoursResponse(null, null, false, day)
                    : new FacilityHoursResponse(hours.getOpensAt(), hours.getClosesAt(), true, day));
        }
        return week;
    }


}
