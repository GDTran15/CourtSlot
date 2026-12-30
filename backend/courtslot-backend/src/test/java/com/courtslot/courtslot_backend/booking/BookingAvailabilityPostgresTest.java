package com.courtslot.courtslot_backend.booking;

import com.courtslot.courtslot_backend.booking.dto.request.BookingItemRequest;
import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;
import com.courtslot.courtslot_backend.booking.service.BookingValidator;
import com.courtslot.courtslot_backend.exception.BookingConflictException;
import com.courtslot.courtslot_backend.exception.GlobalHandlerException;
import com.courtslot.courtslot_backend.schedule.SchedulingPostgresSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BookingAvailabilityPostgresTest extends SchedulingPostgresSupport {
    @Autowired BookingValidator service;
    @Autowired GlobalHandlerException handler;

    @BeforeEach
    void openFacility() {
        int weekday = NOW.plusSeconds(3600).atZone(ZoneId.of(facility.getTimezone())).getDayOfWeek().getValue();
        jdbc.update("insert into facility_hours (facility_id, day_of_week, opens_at, closes_at) "
                + "values (?, ?, '00:00', '23:00')", facility.getId(), weekday);
    }

    private BookingItemRequest item(UUID court, int start, int end) {
        return new BookingItemRequest(court, NOW.plusSeconds(start * 3600L), NOW.plusSeconds(end * 3600L));
    }

    private void validate(BookingItemRequest... items) {
        service.lockAndValidate(new BookingRequest(List.of(items)));
    }

    @ParameterizedTest
    @CsvSource({"3,5", "2,4", "4,6", "2,6", "3,4"})
    void rejectsConfirmedOverlap(int start, int end) {
        booking(courtId, "CONFIRMED", 3 * 3600, 5 * 3600);
        assertThrows(BookingConflictException.class, () -> validate(item(courtId, start, end)));
    }

    @Test
    void checksLaterItemsAndRejectsInternalOverlapInEitherOrder() {
        UUID other = court(facility.getId(), 2);
        blackout(other, 3 * 3600, 5 * 3600);
        assertThrows(BookingConflictException.class, () -> validate(item(courtId, 1, 2), item(other, 4, 6)));
        var first = item(courtId, 2, 4);
        var second = item(courtId, 3, 5);
        assertThrows(BookingConflictException.class, () -> validate(first, second));
        assertThrows(BookingConflictException.class, () -> validate(second, first));
        assertThrows(BookingConflictException.class, () -> validate(first, first));
    }

    @Test
    void adjacentIntervalsAndOtherCourtsDoNotConflict() {
        UUID other = court(facility.getId(), 2);
        booking(courtId, "CONFIRMED", 2 * 3600, 3 * 3600);
        blackout(courtId, 5 * 3600, 6 * 3600);
        validate(item(courtId, 3, 4), item(courtId, 4, 5), item(other, 2, 6));
    }

    @Test
    void ignoresCancelledBookingsAndDeletedBlackouts() {
        booking(courtId, "CANCELLED", 2 * 3600, 3 * 3600);
        blackout(courtId, 3 * 3600, 4 * 3600);
        jdbc.update("update court_blackouts set deleted_at = now() where court_id = ?", courtId);
        validate(item(courtId, 2, 4));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void seesConflictCommittedWhileWaitingForFacilityLock(boolean isBooking) throws Exception {
        var conflict = whileFacilityLocked(
                () -> assertThrows(BookingConflictException.class, () -> validate(item(courtId, 2, 4))),
                () -> {
                    jdbc.queryForObject("select id from courts where id = ? for update", UUID.class, courtId);
                    if (isBooking) booking(courtId, "CONFIRMED", 2 * 3600, 3 * 3600);
                    else blackout(courtId, 2 * 3600, 3 * 3600);
                });
        assertEquals(409, handler.handleScheduleConflict(conflict).getStatusCode().value());
    }
}
