package com.courtslot.courtslot_backend.facility;

import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.schedule.SchedulingPostgresSupport;
import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.user.model.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FacilityPostgresTest extends SchedulingPostgresSupport {
    MvcResult changeStatus(String value) throws Exception {
        return mvc.perform(patch("/api/v1/facility/{id}/status", facility.getId())
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + value + "\"}")).andReturn();
    }

    Facility persisted() { return facilities.findById(facility.getId()).orElseThrow(); }

    MvcResult patchFacility(String json) throws Exception {
        return mvc.perform(patch("/api/v1/facility/{id}", facility.getId())
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(json)).andReturn();
    }

    @Test
    void requestGroupsRequireCreateFieldsButAllowPartialAndEmptyUpdates() throws Exception {
        long count = facilities.count();
        mvc.perform(post("/api/v1/facility").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        assertEquals(count, facilities.count());
        for (String missing : new String[]{"name", "address", "area", "timezone"}) {
            var fields = new java.util.LinkedHashMap<String, String>();
            fields.put("name", "New facility");
            fields.put("address", "New address");
            fields.put("area", "Sydney");
            fields.put("timezone", "UTC");
            fields.remove(missing);
            String body = fields.entrySet().stream().map(e -> "\"" + e.getKey() + "\":\"" + e.getValue() + "\"")
                    .collect(java.util.stream.Collectors.joining(",", "{", "}"));
            mvc.perform(post("/api/v1/facility").header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        assertEquals(count, facilities.count());
        assertEquals(200, patchFacility("{}").getResponse().getStatus());
        assertEquals(200, patchFacility("{\"area\":\"Melbourne\"}").getResponse().getStatus());
        assertEquals("Melbourne", persisted().getArea());
        assertEquals(facility.getName(), persisted().getName());
        assertEquals(facility.getAddress(), persisted().getAddress());
        assertEquals(facility.getTimezone(), persisted().getTimezone());
        mvc.perform(post("/api/v1/facility").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Created\",\"address\":\"New address\",\"area\":\"Sydney\",\"timezone\":\"UTC\"}"))
                .andExpect(status().isCreated());
        assertEquals(count + 1, facilities.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"name", "address", "area", "timezone"})
    void sharedRequestRequiresTextOnlyOnCreateAndEnforcesLimitsOnBoth(String field) throws Exception {
        long count = facilities.count();
        int max = field.equals("name") || field.equals("address") ? 255 : 64;
        var values = new java.util.ArrayList<>(java.util.List.of("null", "\"\"", "\"   \"", "\"" + "x".repeat(max + 1) + "\""));
        if (field.equals("timezone")) values.add("\"Not/AZone\"");
        for (String value : values) {
            var fields = new java.util.LinkedHashMap<String, String>();
            fields.put("name", "\"Valid\""); fields.put("address", "\"Valid\"");
            fields.put("area", "\"Sydney\""); fields.put("timezone", "\"UTC\"");
            fields.put(field, value);
            String create = fields.entrySet().stream().map(e -> "\"" + e.getKey() + "\":" + e.getValue())
                    .collect(java.util.stream.Collectors.joining(",", "{", "}"));
            mvc.perform(post("/api/v1/facility").header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content(create)).andExpect(status().isBadRequest());
            int expected = switch (value) {
                case "null", "\"\"", "\"   \"" -> 200;
                default -> 400;
            };
            assertEquals(expected, patchFacility("{\"" + field + "\":" + value + "}").getResponse().getStatus());
        }
        assertEquals(count, facilities.count());
        assertEquals(facility.getName(), persisted().getName());
        assertEquals(facility.getAddress(), persisted().getAddress());
        assertEquals(facility.getArea(), persisted().getArea());
        assertEquals(facility.getTimezone(), persisted().getTimezone());
    }

    @Test
    void blankPatchFieldsPreserveValuesAlongsideRealChangesWithHistory() throws Exception {
        blackout(courtId, 0, 3600);
        assertEquals(200, patchFacility("""
                {"name":"   ","address":null,"area":"Melbourne","timezone":""}
                """).getResponse().getStatus());
        Facility saved = persisted();
        assertEquals(facility.getName(), saved.getName());
        assertEquals(facility.getAddress(), saved.getAddress());
        assertEquals("Melbourne", saved.getArea());
        assertEquals(facility.getTimezone(), saved.getTimezone());
    }

    @Test
    void migrationsAndEntityValidationSucceedOnPostgres() {
        assertEquals(8, jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success and version is not null", Integer.class));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from pg_extension where extname = 'btree_gist'", Integer.class));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from pg_constraint where conname = 'excl_bookings_no_overlap'", Integer.class));
    }

    @Test
    void postgresEnforcesFacilityUniqueness() {
        assertThrows(DataIntegrityViolationException.class, () -> facilities.saveAndFlush(Facility.builder()
                .name(facility.getName()).address(facility.getAddress()).area("Sydney").timezone("UTC").owner(owner).build()));
    }

    @Test
    void postgresRejectsOverlapButAllowsHalfOpenAdjacency() {
        booking(courtId, "CONFIRMED", 3600, 7200);
        booking(courtId, "CONFIRMED", 7200, 10800);
        assertThrows(DataIntegrityViolationException.class, () -> booking(courtId, "CONFIRMED", 5400, 9000));
    }

    @Test
    void ownerCanDeactivateReactivateAndRepeatBothStates() throws Exception {
        for (String state : new String[]{"INACTIVE", "INACTIVE", "ACTIVE", "ACTIVE"}) {
            assertEquals(204, changeStatus(state).getResponse().getStatus());
            assertEquals(FacilityStatus.valueOf(state), persisted().getStatus());
        }
    }

    @ParameterizedTest
    @CsvSource({"CONFIRMED,-3600,1,409", "CONFIRMED,3600,7200,409",
            "CONFIRMED,-3600,0,204", "CONFIRMED,-7200,-3600,204",
            "CANCELLED,3600,7200,204"})
    void deactivationUsesConfirmedEndBoundary(String state, long start, long end, int expected) throws Exception {
        UUID bookingId = booking(court(facility.getId(), 2), state, start, end);
        assertEquals(expected, changeStatus("INACTIVE").getResponse().getStatus());
        assertEquals(expected == 204 ? FacilityStatus.INACTIVE : FacilityStatus.ACTIVE, persisted().getStatus());
        assertEquals(state, jdbc.queryForObject("select status::text from bookings where id = ?", String.class, bookingId));
    }

    @Test
    void activationDoesNotApplyDeactivationGuard() throws Exception {
        facility.setStatus(FacilityStatus.INACTIVE);
        facilities.saveAndFlush(facility);
        booking(courtId, "CONFIRMED", 3600, 7200);
        assertEquals(204, changeStatus("ACTIVE").getResponse().getStatus());
        assertEquals(FacilityStatus.ACTIVE, persisted().getStatus());
    }

    @Test
    void deactivationIgnoresOtherFacilityBookings() throws Exception {
        Facility other = facilities.saveAndFlush(Facility.builder().name(UUID.randomUUID().toString())
                .address("Other address").area("Sydney").timezone("UTC").owner(owner).build());
        booking(court(other.getId(), 1), "CONFIRMED", 3600, 7200);
        assertEquals(204, changeStatus("INACTIVE").getResponse().getStatus());
    }

    @Test
    void deactivationWaitsForFacilityLockThenSeesCommittedBooking() throws Exception {
        MvcResult result = whileFacilityLocked(() -> changeStatus("INACTIVE"),
                () -> booking(courtId, "CONFIRMED", 3600, 7200));
        assertEquals(409, result.getResponse().getStatus());
        assertEquals(FacilityStatus.ACTIVE, persisted().getStatus());
    }

    @ParameterizedTest
    @CsvSource({"CONFIRMED,-7200,-3600", "CONFIRMED,3600,7200",
            "CANCELLED,-7200,-3600", "CANCELLED,3600,7200"})
    void anyBookingHistoryBlocksTimezoneChangeAndRollsBackOtherFields(String state, long start, long end) throws Exception {
        UUID bookingId = booking(court(facility.getId(), 2), state, start, end);
        assertEquals(422, patchFacility("""
                {"name":"Changed name","address":"Changed address","area":"Changed area","timezone":"UTC"}
                """).getResponse().getStatus());
        Facility saved = persisted();
        assertEquals(facility.getName(), saved.getName());
        assertEquals(facility.getAddress(), saved.getAddress());
        assertEquals(facility.getArea(), saved.getArea());
        assertEquals(facility.getTimezone(), saved.getTimezone());
        assertEquals(facility.getUpdatedAt(), saved.getUpdatedAt());
        assertEquals(state, jdbc.queryForObject("select status::text from bookings where id = ?", String.class, bookingId));
    }

    @ParameterizedTest
    @CsvSource({"-7200,-3600", "3600,7200"})
    void anyBlackoutHistoryBlocksTimezoneChange(long start, long end) throws Exception {
        blackout(court(facility.getId(), 2), start, end);
        assertEquals(422, patchFacility("{\"area\":\"Changed\",\"timezone\":\"UTC\"}").getResponse().getStatus());
        assertEquals("Australia/Sydney", persisted().getTimezone());
        assertEquals("Sydney", persisted().getArea());
        assertEquals(1, jdbc.queryForObject("select count(*) from court_blackouts b join courts c on b.court_id = c.id where c.facility_id = ?",
                Integer.class, facility.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"area\":\"Melbourne\"}", "{\"area\":\"Melbourne\",\"timezone\":\"Australia/Sydney\"}"})
    void omittedOrUnchangedTimezoneAllowsOtherEditsDespiteHistory(String json) throws Exception {
        booking(courtId, "CANCELLED", -7200, -3600);
        blackout(courtId, -7200, -3600);
        assertEquals(200, patchFacility(json).getResponse().getStatus());
        assertEquals("Melbourne", persisted().getArea());
        assertEquals("Australia/Sydney", persisted().getTimezone());
    }

    @Test
    void timezoneChangeWithoutOwnHistoryIgnoresOtherFacilityHistory() throws Exception {
        Facility other = facilities.saveAndFlush(Facility.builder().name(UUID.randomUUID().toString())
                .address("Other address").area("Sydney").timezone("UTC").owner(owner).build());
        UUID otherCourt = court(other.getId(), 1);
        booking(otherCourt, "CONFIRMED", 3600, 7200);
        blackout(otherCourt, -7200, -3600);
        assertEquals(200, patchFacility("{\"timezone\":\"Asia/Bangkok\"}").getResponse().getStatus());
        assertEquals("Asia/Bangkok", persisted().getTimezone());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void timezoneUpdateWaitsForHistoryWriterAndRejectsAfterCommit(boolean isBlackout) throws Exception {
        MvcResult result = whileFacilityLocked(() -> patchFacility("{\"area\":\"Changed\",\"timezone\":\"UTC\"}"), () -> {
            if (isBlackout) blackout(courtId, 3600, 7200);
            else booking(courtId, "CONFIRMED", 3600, 7200);
        });
        assertEquals(422, result.getResponse().getStatus());
        assertEquals("Australia/Sydney", persisted().getTimezone());
        assertEquals("Sydney", persisted().getArea());
    }

    @Test
    void postgresStatusMutationPreservesAuthorization() throws Exception {
        mvc.perform(patch("/api/v1/facility/{id}/status", facility.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isUnauthorized());
        for (Role role : Role.values()) {
            String foreignToken = tokens.generateAccessToken(new CustomUserDetails(user(role)));
            mvc.perform(patch("/api/v1/facility/{id}/status", facility.getId())
                            .header("Authorization", "Bearer " + foreignToken)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))
                    .andExpect(status().isForbidden());
        }
        assertEquals(FacilityStatus.ACTIVE, persisted().getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"status\":null}", "{\"status\":\"UNKNOWN\"}"})
    void invalidStatusDoesNotMutateFacility(String json) throws Exception {
        mvc.perform(patch("/api/v1/facility/{id}/status", facility.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());
        assertEquals(FacilityStatus.ACTIVE, persisted().getStatus());
    }

    // Represents a scheduling writer following the required facility-first lock protocol.
    // Observe an actual PostgreSQL lock wait before committing; no timing-only race assertion.
    @Test
    void domainErrorsReturnProblemDetails() throws Exception {
        var auth = "Bearer " + token;
        mvc.perform(get("/api/v1/facility/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Facility not found"));
        blackout(courtId, 0, 3600);
        mvc.perform(patch("/api/v1/facility/{id}", facility.getId()).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"timezone\":\"UTC\"}"))
                .andExpect(status().is(422))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail").value("Facility timezone cannot change after booking or blackout history exists"));
    }
}
