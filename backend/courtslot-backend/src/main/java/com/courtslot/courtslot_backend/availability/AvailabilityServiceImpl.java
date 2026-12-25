package com.courtslot.courtslot_backend.availability;

import com.courtslot.courtslot_backend.availability.dto.response.AvailabilityResponse;
import com.courtslot.courtslot_backend.availability.dto.response.CourtTimeAvailability;
import com.courtslot.courtslot_backend.availability.dto.response.Slot;
import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.booking.model.BookingItem;
import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import com.courtslot.courtslot_backend.booking.repo.BookingItemRepository;
import com.courtslot.courtslot_backend.booking.repo.BookingRepository;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.model.CourtBlackout;
import com.courtslot.courtslot_backend.court.model.CourtStatus;
import com.courtslot.courtslot_backend.court.repo.CourtBlackoutRepository;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.FacilityInactiveException;
import com.courtslot.courtslot_backend.exception.InvalidScheduleTimeException;
import com.courtslot.courtslot_backend.exception.ResourceNotFoundException;
import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.model.FacilityHour;
import com.courtslot.courtslot_backend.facility.repo.FacilityHoursRepository;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.schedule.FacilityTimeResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AvailabilityServiceImpl implements AvailabilityService {

    private static final Duration SLOT_DURATION = Duration.ofHours(1);

    private final FacilityRepository facilityRepository;
    private final FacilityHoursRepository facilityHoursRepository;
    private final CourtRepository courtRepository;
    private final CourtBlackoutRepository courtBlackoutRepository;
    private final BookingItemRepository bookingItemRepository;

    @Override
    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true)
    public AvailabilityResponse getFacilityAvailability(LocalDate date, UUID facilityId) {

        Facility facility = getActiveFacility(facilityId);

        TimeRange hours = resolveOpeningHours(facility, date);

        List<Court> courts = courtRepository.findAllByStatusAndFacility_IdOrderByNumberAsc(
                CourtStatus.ACTIVE, facilityId);

        List<UUID> courtIds = courts.stream().map(Court::getId).toList();
        Map<UUID, List<TimeRange>> blockedByCourt = loadBlockedTimes(courtIds, hours);
        List<CourtTimeAvailability> availability = new ArrayList<>();
        for (Court court : courts) {
            List<TimeRange> blocked = blockedByCourt.getOrDefault(court.getId(), List.of());
            availability.add(new CourtTimeAvailability(
                    court.getId(), court.getName(), court.getNumber(), buildSlots(hours, blocked)));
        }

        return new AvailabilityResponse(
                facilityId, date, facility.getTimezone(), hours.start(), hours.end(), availability);
    }

    private Facility getActiveFacility(UUID facilityId) {
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility is not existed"));
        if (facility.getStatus() == FacilityStatus.INACTIVE) {
            throw new FacilityInactiveException("Facility is inactive");
        }
        return facility;
    }

    private TimeRange resolveOpeningHours(Facility facility, LocalDate date) {
        short dayOfWeek = (short) date.getDayOfWeek().getValue();

        FacilityHour hours = facilityHoursRepository.findByDayOfWeekAndFacility_Id(dayOfWeek, facility.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Facility hour not found"));

        ZoneId zone = ZoneId.of(facility.getTimezone());
        //change openAt into Instant
        Instant opensAt = FacilityTimeResolver.resolve(date.atTime(hours.getOpensAt()), zone)
                .orElseThrow(() -> new InvalidScheduleTimeException("Invalid facility opening time for the selected date"));
        //change closesAt into Instant
        Instant closesAt = FacilityTimeResolver.resolve(date.atTime(hours.getClosesAt()), zone)
                .orElseThrow(() -> new InvalidScheduleTimeException("Invalid facility closing time for the selected date"));
        return new TimeRange(opensAt, closesAt);
    }

    private Map<UUID, List<TimeRange>> loadBlockedTimes(List<UUID> courtIds, TimeRange hours) {
        if (courtIds.isEmpty()) {
            return Map.of();
        }

        Map<UUID, List<TimeRange>> blocked = new HashMap<>();
        List<CourtBlackout> blackouts = courtBlackoutRepository.findActiveBlackoutsByCourtIdsAndTimeRange(
                courtIds, hours.start(), hours.end());
        for (CourtBlackout blackout : blackouts) {
            blocked.computeIfAbsent(blackout.getCourt().getId(), id -> new ArrayList<>())
                    .add(new TimeRange(blackout.getStartsAt(), blackout.getEndsAt()));
        }

        List<BookingItem> bookingItems = bookingItemRepository.findBookingItemByStatusAndCourtIdsAndTimeRange(
                courtIds, BookingStatus.CONFIRMED, hours.start(), hours.end());
        for (BookingItem bookingItem : bookingItems) {
            blocked.computeIfAbsent(bookingItem.getCourt().getId(), id -> new ArrayList<>())
                    .add(new TimeRange(bookingItem.getStartsAt(), bookingItem.getEndsAt()));
        }
        return blocked;
    }

    private List<Slot> buildSlots(TimeRange hours, List<TimeRange> blocked) {
        List<Slot> slots = new ArrayList<>();
        Instant start = hours.start();
        Instant end = start.plus(SLOT_DURATION);
        while (!end.isAfter(hours.end())) {
            TimeRange slot = new TimeRange(start, end);
            boolean available = blocked.stream().noneMatch(slot::overlaps);
            slots.add(new Slot(start, end, available));
            start = end;
            end = start.plus(SLOT_DURATION);
        }
        return slots;
    }

    private record TimeRange(Instant start, Instant end) {
        boolean overlaps(TimeRange other) {
            return start.isBefore(other.end) && end.isAfter(other.start);
        }
    }
}
