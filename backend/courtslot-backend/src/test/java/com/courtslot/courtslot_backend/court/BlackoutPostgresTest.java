package com.courtslot.courtslot_backend.court;

import com.courtslot.courtslot_backend.schedule.SchedulingPostgresSupport;
import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.model.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BlackoutPostgresTest extends SchedulingPostgresSupport {
    static final String PATH = "/api/v1/court/{id}/blackouts";
    static final String BODY = """
            {"startsAt":"2026-12-16T23:00","endsAt":"2026-12-17T01:00","reason":"Maintenance"}
            """;

    MvcResult create(String body) throws Exception {
        return mvc.perform(post(PATH, courtId).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    }

    int count() {
        return jdbc.queryForObject("select count(*) from court_blackouts where court_id=?", Integer.class, courtId);
    }

    @Test
    void scheduleErrorsReturnProblemDetails() throws Exception {
        assertProblem(BODY.replace("23:00", "23:01"), 400, "Use a whole hour in facility local time");
        blackout(courtId, 0, 3600);
        assertProblem(BODY, 409, "Court already has a booking or blackout in this interval");
        jdbc.update("update courts set status='INACTIVE' where id=?", courtId);
        assertProblem(BODY, 400, "Court is inactive");
    }

    void assertProblem(String body, int code, String detail) throws Exception {
        mvc.perform(post(PATH, courtId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(code))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.detail").value(detail));
    }

    @Test
    void ownerOnlyAndActiveResourcesRequired() throws Exception {
        mvc.perform(post(PATH, courtId).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        for (AppUser other : java.util.List.of(customer, user(Role.OWNER))) {
            mvc.perform(post(PATH, courtId).contentType(MediaType.APPLICATION_JSON).content(BODY)
                    .header("Authorization", "Bearer " + tokens.generateAccessToken(new CustomUserDetails(other))))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(PATH, UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content(BODY)
                .header("Authorization", "Bearer " + token)).andExpect(status().isNotFound());
        jdbc.update("update courts set status='INACTIVE' where id=?", courtId);
        assertEquals(400, create(BODY).getResponse().getStatus());
        jdbc.update("update courts set status='ACTIVE' where id=?", courtId);
        jdbc.update("update facilities set status='INACTIVE' where id=?", facility.getId());
        assertEquals(400, create(BODY).getResponse().getStatus());
        assertEquals(0, count());
    }

    @Test
    void acceptsNowOutsideHoursAndLongMultiDayRangesInLocalTime() throws Exception {
        var response = create(BODY.replace("2026-12-17", "2030-12-17")).getResponse();
        assertEquals(201, response.getStatus());
        UUID id = jdbc.queryForObject("select id from court_blackouts where court_id=? and starts_at=? and ends_at=? and reason=?",
                UUID.class, courtId, Timestamp.from(NOW), Timestamp.from(Instant.parse("2030-12-16T14:00:00Z")), "Maintenance");
        assertTrue(response.getHeader("Location").endsWith("/court/" + courtId + "/blackouts/" + id));
    }

    @Test
    void validatesLocalHourAtNonIntegralUtcOffset() throws Exception {
        jdbc.update("update facilities set timezone='Asia/Kathmandu' where id=?", facility.getId());
        assertEquals(201, create(BODY).getResponse().getStatus());
        assertEquals(Instant.parse("2026-12-16T17:15:00Z"), jdbc.queryForObject(
                "select starts_at from court_blackouts where court_id=?", Timestamp.class, courtId).toInstant());
    }

    @Test
    void rejectsInvalidInputAndDstGapsOrFolds() throws Exception {
        for (String invalid : java.util.List.of("{}", BODY.replace("Maintenance", " "),
                BODY.replace("Maintenance", "x".repeat(256)), BODY.replace("23:00", "22:00"),
                BODY.replace("23:00", "23:00Z"), BODY.replace("01:00", "01:00+11:00"),
                BODY.replace("23:00", "23:01"), BODY.replace("01:00", "01:00:00.000001"),
                BODY.replace("2026-12-17T01:00", "2026-12-16T23:00"),
                BODY.replace("2026-12-17T01:00", "2026-12-16T22:00"),
                BODY.replace("2026-12-16T23:00", "2027-04-04T02:00").replace("2026-12-17", "2027-04-05"),
                BODY.replace("2026-12-17T01:00", "2027-10-03T02:00"))) {
            assertEquals(400, create(invalid).getResponse().getStatus(), invalid);
        }
        assertEquals(0, count());
    }

    @ParameterizedTest
    @CsvSource({"-3600,0,201","7200,10800,201","-3600,1,409","7199,10800,409",
            "0,7200,409","-3600,10800,409","60,120,409"})
    void halfOpenConflictsForBookingsAndBlackouts(long start, long end, int expected) throws Exception {
        booking(courtId, "CONFIRMED", start, end);
        assertEquals(expected, create(BODY).getResponse().getStatus());
        UUID second = court(facility.getId(), 2);
        blackout(second, start, end);
        courtId = second;
        assertEquals(expected, create(BODY).getResponse().getStatus());
        assertEquals(expected == 201 ? 2 : 1, count());
    }

    @Test
    void ignoresCancelledAndOtherCourtsAndEnforcesDatabaseExclusion() throws Exception {
        booking(courtId, "CANCELLED", 0, 7200);
        booking(court(facility.getId(), 2), "CONFIRMED", 0, 7200);
        blackout(court(facility.getId(), 3), 0, 7200);
        assertEquals(201, create(BODY).getResponse().getStatus());
        assertThrows(DataIntegrityViolationException.class, () -> blackout(courtId, 0, 3600));
        assertEquals(1, count());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechecksAfterConcurrentWriterCommits(boolean isBooking) throws Exception {
        var result = whileFacilityLocked(() -> create(BODY), () -> {
            jdbc.queryForObject("select id from courts where id=? for update nowait", UUID.class, courtId);
            if (isBooking) booking(courtId, "CONFIRMED", 0, 3600);
            else blackout(courtId, 0, 3600);
        });
        assertEquals(409, result.getResponse().getStatus());
        assertEquals(isBooking ? 0 : 1, count());
    }

    @Test
    void blackoutRollsBackWithTheEnclosingTransaction() {
        new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
            try {
                assertEquals(201, create(BODY).getResponse().getStatus());
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
            assertEquals(1, count());
            tx.setRollbackOnly();
        });
        assertEquals(0, count());
    }

    @Test
    void concurrentBlackoutsHaveOneWinner() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> create(BODY));
            var second = pool.submit(() -> create(BODY));
            assertEquals(java.util.Set.of(201, 409), java.util.Set.of(
                    first.get(10, TimeUnit.SECONDS).getResponse().getStatus(),
                    second.get(10, TimeUnit.SECONDS).getResponse().getStatus()));
            assertEquals(1, count());
        }
    }
}
