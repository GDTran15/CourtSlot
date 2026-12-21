package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.booking.repo.BookingRepository;
import com.courtslot.courtslot_backend.court.dto.request.BlackoutRequest;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.FacilityInactiveException;
import com.courtslot.courtslot_backend.exception.ResourceNotFoundException;
import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.schedule.TimeValidator;
import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import com.courtslot.courtslot_backend.court.model.CourtBlackout;
import com.courtslot.courtslot_backend.court.model.CourtStatus;
import com.courtslot.courtslot_backend.court.repo.CourtBlackoutRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import com.courtslot.courtslot_backend.exception.InactiveCourtBlackoutException;
import com.courtslot.courtslot_backend.exception.BlackoutConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BlackoutServiceImpl implements BlackoutService {
    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final TimeValidator timeValidator;
    private final BookingRepository bookingRepository;
    private final CourtBlackoutRepository courtBlackoutRepository;

    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public UUID createBlackout(UUID courtId, UUID ownerId, BlackoutRequest request) {
        UUID facilityId = courtRepository.findFacilityIdById(courtId)
                .orElseThrow(() -> new ResourceNotFoundException("Court not found"));
        Facility facility = facilityRepository.findByIdForUpdate(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the facility owner can create a blackout");
        }
        if (facility.getStatus() != FacilityStatus.ACTIVE) {
            throw new FacilityInactiveException("Facility is inactive");
        }
        Court court = courtRepository.findByIdForUpdate(courtId)
                .filter(c -> facilityId.equals(c.getFacility().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Court not found"));

        if (court.getStatus() != CourtStatus.ACTIVE) {
            throw new InactiveCourtBlackoutException("Court is inactive");
        }

        //get timezone
        ZoneId zone = ZoneId.of(facility.getTimezone());
        //resolve timezone
        Instant start = timeValidator.resolveHour(request.startsAt(), zone);
        Instant end = timeValidator.resolveHour(request.endsAt(), zone);
        timeValidator.validateRange(start, end);

        //Overlap checking
        if (bookingRepository.existsOverlappingBooking(courtId, BookingStatus.CONFIRMED, start, end)
                || courtBlackoutRepository.existsOverlappingBlackout(courtId, start, end)) {
            throw new BlackoutConflictException("Court already has a booking or blackout in this interval");
        }
        return courtBlackoutRepository.save(CourtBlackout.builder().court(court)
                .startsAt(start).endsAt(end).reason(request.reason()).build()).getId();
    }
}
