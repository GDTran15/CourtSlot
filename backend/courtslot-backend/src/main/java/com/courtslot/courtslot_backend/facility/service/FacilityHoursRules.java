package com.courtslot.courtslot_backend.facility.service;

import com.courtslot.courtslot_backend.booking.repo.BookingRepository.BookingInterval;
import com.courtslot.courtslot_backend.exception.FacilityHoursConflictException;
import com.courtslot.courtslot_backend.exception.InvalidFacilityHoursException;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityHoursRequest;
import com.courtslot.courtslot_backend.facility.model.FacilityHour;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Component
@RequiredArgsConstructor
public class FacilityHoursRules {


    private final Validator validator;

    public Map<Short, FacilityHoursRequest> validate(List<FacilityHoursRequest> request) {
        if (request == null || request.size() > 7) {
            throw new InvalidFacilityHoursException("Provide an array of at most seven open weekdays");
        }
        Map<Short, FacilityHoursRequest> week = new TreeMap<>();
        for (FacilityHoursRequest day : request) {
            if (day == null || !validator.validate(day).isEmpty()) {
                throw new InvalidFacilityHoursException("Each entry requires a weekday from 1 to 7 and both local times");
            }
            if (!day.opensAt().isBefore(day.closesAt())) {
                throw new InvalidFacilityHoursException("Opening time must be before closing time on the same day");
            }
            if (day.opensAt().getNano() % 1000 != 0 || day.closesAt().getNano() % 1000 != 0) {
                throw new InvalidFacilityHoursException("Times must not exceed microsecond precision");
            }
            if (week.putIfAbsent(day.dayOfWeek(), day) != null) {
                throw new InvalidFacilityHoursException("Duplicate weekday");
            }
        }
        return week;
    }

    public void protectBookings(ZoneId zone,
                                Map<Short, FacilityHour> previous,
                                Map<Short, FacilityHoursRequest> proposed,
                                List<BookingInterval> bookings) {

        for (BookingInterval booking : bookings) {
            LocalDate date = booking.getStartsAt().atZone(zone).toLocalDate();
            short weekday = (short) date.getDayOfWeek().getValue();
            FacilityHoursRequest day = proposed.get(weekday);
            //
            if (day == null || !date.equals(booking.getEndsAt().atZone(zone).toLocalDate())) {
                throw new FacilityHoursConflictException();
            }

            Instant opens = boundary(date, day.opensAt(), zone);
            Instant closes = boundary(date, day.closesAt(), zone);
            if (booking.getStartsAt().isBefore(opens) || booking.getEndsAt().isAfter(closes)) {
                throw new FacilityHoursConflictException();
            }
            FacilityHour oldDay = previous.get(weekday);
            if (oldDay == null || !oldDay.getOpensAt().equals(day.opensAt())) {
                Duration fromOpening = Duration.between(opens, booking.getStartsAt());
                if (fromOpening.getNano() != 0 || fromOpening.getSeconds() % 3600 != 0) {
                    throw new FacilityHoursConflictException();
                }
            }
        }

    }

    private Instant boundary(LocalDate date, LocalTime time, ZoneId zone) {
        LocalDateTime local = date.atTime(time);
        var offsets = zone.getRules().getValidOffsets(local);
        if (offsets.size() != 1) throw new FacilityHoursConflictException();
        return local.toInstant(offsets.getFirst());
    }

}
