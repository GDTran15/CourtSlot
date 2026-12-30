package com.courtslot.courtslot_backend.booking.service;

import com.courtslot.courtslot_backend.booking.dto.request.BookingItemRequest;
import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.model.CourtStatus;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.InvalidScheduleTimeException;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.model.FacilityHour;
import com.courtslot.courtslot_backend.facility.repo.FacilityHoursRepository;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.schedule.CourtSchedule;
import com.courtslot.courtslot_backend.booking.repo.BookingItemRepository;
import com.courtslot.courtslot_backend.court.repo.CourtBlackoutRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class BookingTimeValidationTest {
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final Instant now = Instant.parse("2027-01-04T00:00:00Z");
    private final FacilityHour hours = new FacilityHour(Facility.builder().build(), (short) 1,
            LocalTime.of(6, 0), LocalTime.of(18, 0));
    private final BookingValidator service = setup(now, "Asia/Bangkok", hours);

    private BookingValidator setup(Instant current, String zone, FacilityHour hours) {
        var facilities = mock(FacilityRepository.class);
        var courts = mock(CourtRepository.class);
        var schedule = mock(FacilityHoursRepository.class);
        UUID id = UUID.randomUUID();
        Facility facility = Facility.builder().id(id).timezone(zone).build();
        when(courts.findFacilityIdById(first)).thenReturn(Optional.of(id));
        when(facilities.findByIdForUpdate(id)).thenReturn(Optional.of(facility));
        when(courts.findAllByFacilityIdAndCourtIds(anyList(), eq(id))).thenAnswer(call ->
                call.<List<UUID>>getArgument(0).stream().map(courtId ->
                        Court.builder().id(courtId).facility(facility).status(CourtStatus.ACTIVE).build()).toList());
        when(schedule.findAllByFacility_Id(id)).thenReturn(List.of(hours));
        return new BookingValidator(facilities, courts, schedule,
                new CourtSchedule(mock(CourtBlackoutRepository.class), mock(BookingItemRepository.class)),
                Clock.fixed(current, ZoneOffset.UTC));
    }

    private BookingRequest request(Instant start, Instant end) {
        return new BookingRequest(List.of(new BookingItemRequest(first, start, end)));
    }

    @Test
    void acceptsInclusiveLeadAndHorizon() {
        service.lockAndValidate(request(now.plusSeconds(3600), now.plusSeconds(10800)));
        Instant latest = now.plus(Duration.ofDays(7));
        service.lockAndValidate(request(latest, latest.plusSeconds(3600)));
    }

    @Test
    void rejectsJustOutsideStartWindow() {
        for (Instant start : List.of(now.plusSeconds(3600).minusNanos(1), now.plus(Duration.ofDays(7)).plusNanos(1))) {
            assertThrows(InvalidScheduleTimeException.class,
                    () -> service.lockAndValidate(request(start, start.plusSeconds(3600))));
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {-3600, 0, 1800, 3601, 5400})
    void rejectsInvalidDurationOnSecondCourt(long seconds) {
        Instant start = now.plusSeconds(3600);
        var booking = new BookingRequest(List.of(new BookingItemRequest(first, start, start.plusSeconds(3600)),
                new BookingItemRequest(second, start, start.plusSeconds(seconds))));
        assertThrows(InvalidScheduleTimeException.class, () -> service.lockAndValidate(booking));
    }

    @Test
    void rejectsFractionalSecond() {
        assertThrows(InvalidScheduleTimeException.class, () -> service.lockAndValidate(
                request(now.plusSeconds(3600), now.plusSeconds(7200).plusNanos(1))));
    }

    @Test
    void checksBothLocalBoundariesAndClosedDays() {
        hours.changeHours(LocalTime.of(9, 0), hours.getClosesAt());
        Instant open = now.plusSeconds(7200);
        Instant close = now.plusSeconds(11 * 3600);
        service.lockAndValidate(request(open, close));
        assertThrows(InvalidScheduleTimeException.class, () -> service.lockAndValidate(
                request(open.minusSeconds(1), close.minusSeconds(1))));
        assertThrows(InvalidScheduleTimeException.class, () -> service.lockAndValidate(
                request(open.plusSeconds(1), close.plusSeconds(1))));
        assertThrows(InvalidScheduleTimeException.class, () -> service.lockAndValidate(
                request(open.plus(Duration.ofDays(1)), close.plus(Duration.ofDays(1)))));
    }

    @Test
    void usesLocalWeekdayAcrossUtcMidnight() {
        var tuesday = new FacilityHour(hours.getFacility(), (short) 2, hours.getOpensAt(), hours.getClosesAt());
        Instant start = Instant.parse("2027-01-04T23:00:00Z");
        setup(now, "Asia/Bangkok", tuesday).lockAndValidate(request(start, start.plusSeconds(3600)));
    }

    @Test
    void countsElapsedHourAcrossSpringGapAndRejectsNonexistentOpening() {
        var sunday = new FacilityHour(hours.getFacility(), (short) 7, LocalTime.of(1, 0), LocalTime.of(3, 0));
        Instant start = Instant.parse("2027-03-14T06:00:00Z");
        var dst = setup(start.minusSeconds(3600), "America/New_York", sunday);
        var booking = request(start, start.plusSeconds(3600));
        dst.lockAndValidate(booking);
        sunday.changeHours(LocalTime.of(2, 0), sunday.getClosesAt());
        assertThrows(InvalidScheduleTimeException.class, () -> dst.lockAndValidate(booking));
    }
}
