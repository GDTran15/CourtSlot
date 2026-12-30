package com.courtslot.courtslot_backend.booking.service;

import com.courtslot.courtslot_backend.booking.dto.request.BookingItemRequest;
import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;
import com.courtslot.courtslot_backend.booking.model.BookingItem;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.BookingConflictException;
import com.courtslot.courtslot_backend.exception.CourtInactiveException;
import com.courtslot.courtslot_backend.exception.FacilityInactiveException;
import com.courtslot.courtslot_backend.exception.InvalidScheduleTimeException;
import com.courtslot.courtslot_backend.exception.ResourceNotFoundException;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.model.FacilityHour;
import com.courtslot.courtslot_backend.facility.repo.FacilityHoursRepository;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.schedule.CourtSchedule.TimeRange;
import com.courtslot.courtslot_backend.schedule.CourtSchedule;
import com.courtslot.courtslot_backend.schedule.FacilityTimeResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class BookingValidator {

    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final FacilityHoursRepository hoursRepository;
    private final CourtSchedule courtSchedule;
    private final Clock clock;

    @Transactional
    public Map<UUID, Court> lockAndValidate(BookingRequest request) {
        List<BookingItemRequest> items = request.bookingItemRequestList();
        UUID facilityId = courtRepository.findFacilityIdById(items.getFirst().courtId())
                .orElseThrow(() -> new ResourceNotFoundException("Facility id not found"));
        Facility facility = facilityRepository.findByIdForUpdate(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        if (!facility.isActive()) {
            throw new FacilityInactiveException("facility is inactive");
        }

        // The batch query locks the facility's requested courts in UUID order.
        List<UUID> courtIds = items.stream().map(BookingItemRequest::courtId).distinct().toList();
        List<Court> courts = courtRepository.findAllByFacilityIdAndCourtIds(courtIds, facilityId);
        if (courts.size() != courtIds.size()) {
            throw new ResourceNotFoundException("Court not found at facility");
        }
        if (!courts.stream().allMatch(Court::isActive)) {
            throw new CourtInactiveException("Court is inactive");
        }

        ZoneId zone = ZoneId.of(facility.getTimezone());
        List<FacilityHour> weeklyHours = hoursRepository.findAllByFacility_Id(facilityId);
        Instant now = clock.instant();
        for (BookingItemRequest item : items) {
            bookingTimeValidation(item, now, zone, weeklyHours);
        }
        validateAvailability(items, courtIds);
        Map<UUID, Court> byId = new HashMap<>();
        courts.forEach(court -> byId.put(court.getId(), court));
        return byId;
    }

    private void validateAvailability(List<BookingItemRequest> items, List<UUID> courtIds) {
        Instant start = items.stream().map(BookingItemRequest::startsAt).min(Instant::compareTo).orElseThrow();
        Instant end = items.stream().map(BookingItemRequest::endsAt).max(Instant::compareTo).orElseThrow();
        Map<UUID, List<TimeRange>> schedule = courtSchedule.loadBlockedTimes(courtIds, new TimeRange(start, end));

        for (BookingItemRequest item : items) {
            TimeRange requested = new TimeRange(item.startsAt(), item.endsAt());
            List<TimeRange> blocked = schedule.computeIfAbsent(item.courtId(), id -> new ArrayList<>());
            if (blocked.stream().anyMatch(requested::overlaps)) {
                throw new BookingConflictException("Court " + item.courtId()
                        + " is unavailable from " + item.startsAt() + " to " + item.endsAt() + ".");
            }
            // Later items in this request must also respect this interval.
            blocked.add(requested);
        }
    }

    private void bookingTimeValidation(BookingItemRequest item, Instant now, ZoneId zone,
                                       List<FacilityHour> weeklyHours) {
        Instant start = item.startsAt();
        Instant end = item.endsAt();

        if (start.isBefore(now.plus(Duration.ofMinutes(60)))) {
            throw new InvalidScheduleTimeException("Book at least 60 minutes in advance");
        }
        if (start.isAfter(now.plus(Duration.ofDays(7)))) {
            throw new InvalidScheduleTimeException("Book at most 7 days in advance");
        }

        // PostgreSQL stores timestamps to microsecond precision.
        if (start.getNano() % 1000 != 0 || end.getNano() % 1000 != 0) {
            throw new InvalidScheduleTimeException("Booking times must not exceed microsecond precision");
        }
        if (!BookingItem.hasValidDuration(start, end)) {
            throw new InvalidScheduleTimeException("Duration must be a positive multiple of 60 minutes");
        }

        LocalDate date = start.atZone(zone).toLocalDate();

        FacilityHour hours = weeklyHours.stream()
                .filter(h -> h.getDayOfWeek() == date.getDayOfWeek().getValue())
                .findFirst()
                .orElseThrow(() -> new InvalidScheduleTimeException("Facility is closed on this day"));
        Instant open = FacilityTimeResolver.resolve(date.atTime(hours.getOpensAt()), zone)
                .orElseThrow(() -> new InvalidScheduleTimeException("Invalid facility opening time"));
        Instant close = FacilityTimeResolver.resolve(date.atTime(hours.getClosesAt()), zone)
                .orElseThrow(() -> new InvalidScheduleTimeException("Invalid facility closing time"));
        if (start.isBefore(open) || end.isAfter(close)) {
            throw new InvalidScheduleTimeException("Booking must be within facility opening hours");
        }
    }
}
