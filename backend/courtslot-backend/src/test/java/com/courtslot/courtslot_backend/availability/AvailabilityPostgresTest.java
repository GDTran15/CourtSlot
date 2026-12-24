package com.courtslot.courtslot_backend.availability;

import com.courtslot.courtslot_backend.schedule.SchedulingPostgresSupport;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AvailabilityPostgresTest extends SchedulingPostgresSupport {
    // The fixed clock in SchedulingPostgresSupport is 23:00 on 16 Dec in Sydney.
    private static final String DATE = "2026-12-17";
    private static final long OPEN = 9 * 3600L;

    void hours(String date, String from, String to) {
        jdbc.update("insert into facility_hours (facility_id, day_of_week, opens_at, closes_at) values (?,?, cast(? as time), cast(? as time))",
            facility.getId(), LocalDate.parse(date).getDayOfWeek().getValue(), from, to);
    }

    ResultActions availability(String date) throws Exception {
        return mvc.perform(get("/api/v1/facilities/{facilityId}/availability", facility.getId()).param("date", date));
    }

    @Test
    void bookingCrossingOpeningBlocksFirstSlot() throws Exception {
        hours(DATE, "08:00", "11:00");
        booking(courtId, "CONFIRMED", OPEN - 3600, OPEN + 3600);
        availability(DATE).andExpect(status().isOk())
            .andExpect(jsonPath("$.courts[0].slots[0].available").value(false))
            .andExpect(jsonPath("$.courts[0].slots[1].available").value(true));
    }

    @Test
    void bookingCrossingClosingBlocksLastSlot() throws Exception {
        hours(DATE, "08:00", "11:00");
        booking(courtId, "CONFIRMED", OPEN + 7200, OPEN + 14400);
        availability(DATE).andExpect(status().isOk())
            .andExpect(jsonPath("$.courts[0].slots[1].available").value(true))
            .andExpect(jsonPath("$.courts[0].slots[2].available").value(false));
    }

    @Test
    void inactiveCourtOmittedFromPublicResults() throws Exception {
        hours(DATE, "08:00", "11:00");
        var inactive = court(facility.getId(), 2);
        jdbc.update("update courts set status='INACTIVE' where id=?", inactive);
        availability(DATE).andExpect(status().isOk())
            .andExpect(jsonPath("$.courts[0].courtId").value(courtId.toString()))
            .andExpect(jsonPath("$.courts.length()").value(1));
    }

    @Test
    void checkBoundariesAndIsolation() throws Exception {
        hours(DATE, "08:00", "11:30");
        var second = court(facility.getId(), 2);
        booking(courtId, "CONFIRMED", OPEN + 3600, OPEN + 7200);
        booking(courtId, "CANCELLED", OPEN + 7200, OPEN + 10800);
        blackout(second, OPEN - 3600, OPEN + 3600);
        blackout(second, OPEN + 7200, OPEN + 14400);
        availability(DATE).andExpect(status().isOk())
            .andExpect(jsonPath("$.courts[0].slots.length()").value(3))
            .andExpect(jsonPath("$.courts[0].slots[0].startsAt").value("2026-12-16T21:00:00Z"))
            .andExpect(jsonPath("$.courts[0].slots[0].available").value(true))
            .andExpect(jsonPath("$.courts[0].slots[1].available").value(false))
            .andExpect(jsonPath("$.courts[0].slots[2].available").value(true))
            .andExpect(jsonPath("$.courts[1].slots[0].available").value(false))
            .andExpect(jsonPath("$.courts[1].slots[1].available").value(true))
            .andExpect(jsonPath("$.courts[1].slots[2].available").value(false));
    }

    @Test
    void deletedBlackoutIsIgnored() throws Exception {
        hours(DATE, "08:00", "11:00");
        blackout(courtId, OPEN, OPEN + 3600);
        jdbc.update("update court_blackouts set deleted_at=current_timestamp where court_id=?", courtId);
        availability(DATE).andExpect(status().isOk()).andExpect(jsonPath("$.courts[0].slots[0].available").value(true));
    }

    @ParameterizedTest
    @CsvSource({
        "2027-10-03, 02:30, 06:00, opening",
        "2027-10-03, 01:00, 02:30, closing",
        "2027-04-04, 02:30, 06:00, opening",
        "2027-04-04, 01:00, 02:30, closing"
    })
    void rejectsNonexistentOrAmbiguousBoundary(String date, String from, String to, String boundary) throws Exception {
        hours(date, from, to);
        availability(date).andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
            .andExpect(jsonPath("$.detail").value("Invalid facility " + boundary + " time for the selected date"));
    }
}
