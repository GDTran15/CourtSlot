package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import com.courtslot.courtslot_backend.booking.repo.BookingItemRepository;
import com.courtslot.courtslot_backend.booking.repo.BookingRepository;
import com.courtslot.courtslot_backend.court.dto.request.BlackoutRequest;
import com.courtslot.courtslot_backend.court.dto.response.BlackoutResponse;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.model.CourtBlackout;
import com.courtslot.courtslot_backend.court.model.CourtStatus;
import com.courtslot.courtslot_backend.court.repo.CourtBlackoutRepository;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.BlackoutConflictException;
import com.courtslot.courtslot_backend.exception.FacilityInactiveException;
import com.courtslot.courtslot_backend.exception.InactiveCourtBlackoutException;
import com.courtslot.courtslot_backend.exception.ResourceNotFoundException;
import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.schedule.TimeValidator;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BlackoutServiceImpl implements BlackoutService {
    private final Clock clock;
    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final TimeValidator timeValidator;
    private final BookingRepository bookingRepository;
    private final CourtBlackoutRepository courtBlackoutRepository;
    private final BookingItemRepository bookingItemRepository;

    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public UUID createBlackout(UUID courtId, UUID ownerId, BlackoutRequest request) {
        Court court = lockOwnedCourt(courtId, ownerId);
        Facility facility = court.getFacility();
        if (facility.getStatus() != FacilityStatus.ACTIVE) {
            throw new FacilityInactiveException("Facility is inactive");
        }
        if (court.getStatus() != CourtStatus.ACTIVE) {
            throw new InactiveCourtBlackoutException("Court is inactive");
        }

        ZoneId zone = ZoneId.of(facility.getTimezone());
        Instant start = timeValidator.resolveHour(request.startsAt(), zone);
        Instant end = timeValidator.resolveHour(request.endsAt(), zone);
        timeValidator.validateRange(start, end);

        if (bookingItemRepository.existsOverlappingBooking(courtId, BookingStatus.CONFIRMED, start, end)
                || courtBlackoutRepository.existsOverlappingBlackout(courtId, start, end)) {
            throw new BlackoutConflictException("Court already has a booking or blackout in this interval");
        }
        return courtBlackoutRepository.saveAndFlush(CourtBlackout.builder().court(court)
                .startsAt(start).endsAt(end).reason(request.reason()).build()).getId();
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @PreAuthorize("hasRole('OWNER')")
    public List<BlackoutResponse> getBlackoutList(UUID courtId, UUID ownerId) {
        Court court = courtRepository.findById(courtId)
                .orElseThrow(() -> new ResourceNotFoundException("Court not found"));
        verifyOwner(court.getFacility(), ownerId);
        return courtBlackoutRepository.findByCourt_IdAndDeletedAtIsNullOrderByStartsAtAsc(courtId).stream()
                .map(b -> new BlackoutResponse(courtId, b.getId(), b.getStartsAt(), b.getEndsAt()))
                .toList();
    }

    @Override
    @Transactional
    @PreAuthorize("hasRole('OWNER')")
    public void deleteBlackout(UUID courtId, UUID blackoutId, UUID ownerId) {
        lockOwnedCourt(courtId, ownerId);
        CourtBlackout blackout = courtBlackoutRepository.findByIdAndCourt_IdAndDeletedAtIsNull(blackoutId, courtId)
                .orElseThrow(() -> new ResourceNotFoundException("Blackout not found"));
        blackout.setDeletedAt(clock.instant());
        courtBlackoutRepository.flush();
    }

    private Court lockOwnedCourt(UUID courtId, UUID ownerId) {
        UUID facilityId = courtRepository.findFacilityIdById(courtId)
                .orElseThrow(() -> new ResourceNotFoundException("Court not found"));
        Facility facility = facilityRepository.findByIdForUpdate(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        verifyOwner(facility, ownerId);
        return courtRepository.findByIdForUpdate(courtId)
                .filter(c -> facilityId.equals(c.getFacility().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Court not found"));
    }

    private void verifyOwner(Facility facility, UUID ownerId) {
        if (!facility.getOwner().getId().equals(ownerId)) {
            throw new AccessDeniedException("Only the facility owner can manage blackouts");
        }
    }
}
