package com.courtslot.courtslot_backend.facility;

import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.token.service.TokenService;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.model.Role;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.sql.Timestamp;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.open-in-view=false", "app.bootstrap.admin.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(FacilityPostgresTest.FixedTime.class)
class FacilityPostgresTest {
    static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");

    @TestConfiguration
    static class FixedTime {
        @Bean @Primary
        Clock testClock() { return Clock.fixed(NOW, ZoneOffset.UTC); }
    }

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired FacilityRepository facilities;
    @Autowired AppUserRepository users;
    @Autowired TokenService tokens;
    @Autowired PlatformTransactionManager transactionManager;
    Facility facility;
    AppUser owner;
    AppUser customer;
    UUID courtId;
    String token;

    @BeforeEach
    void setUp() {
        owner = user(Role.OWNER);
        customer = user(Role.CUSTOMER);
        token = tokens.generateAccessToken(new CustomUserDetails(owner));
        facility = facilities.saveAndFlush(Facility.builder().name(UUID.randomUUID().toString())
                .address("Test address").area("Sydney").timezone("Australia/Sydney").owner(owner).build());
        courtId = court(facility.getId(), 1);
    }

    AppUser user(Role role) {
        return users.saveAndFlush(AppUser.builder().email(UUID.randomUUID() + "@example.com")
                .passwordHash("unused").role(role).build());
    }

    UUID court(UUID facilityId, int number) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into courts (id, facility_id, name, number, sport_type, price_per_hour) values (?, ?, ?, ?, 'BADMINTON', 20)",
                id, facilityId, "Court " + number, number);
        return id;
    }

    UUID booking(UUID court, String status, long startsInSeconds, long endsInSeconds) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into bookings (id, customer_id, court_id, starts_at, ends_at, status, total_price, created_at, cancelled_at)
                values (?, ?, ?, ?, ?, cast(? as booking_status), 20, ?, ?)
                """, id, customer.getId(), court, Timestamp.from(NOW.plusSeconds(startsInSeconds)),
                Timestamp.from(NOW.plusSeconds(endsInSeconds)), status, Timestamp.from(NOW.minusSeconds(86400)),
                status.equals("CANCELLED") ? Timestamp.from(NOW) : null);
        return id;
    }

    MvcResult changeStatus(String value) throws Exception {
        return mvc.perform(patch("/api/v1/facility/{id}/status", facility.getId())
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + value + "\"}")).andReturn();
    }

    Facility persisted() { return facilities.findById(facility.getId()).orElseThrow(); }

    void blackout(UUID court, long start, long end) {
        jdbc.update("insert into court_blackouts (court_id, starts_at, ends_at, reason) values (?, ?, ?, 'Maintenance')",
                court, Timestamp.from(NOW.plusSeconds(start)), Timestamp.from(NOW.plusSeconds(end)));
    }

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
    void sharedRequestRejectsInvalidSuppliedFieldsInBothGroups(String field) throws Exception {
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
            assertEquals(400, patchFacility("{\"" + field + "\":" + value + "}").getResponse().getStatus());
        }
        assertEquals(count, facilities.count());
        assertEquals(facility.getName(), persisted().getName());
        assertEquals(facility.getAddress(), persisted().getAddress());
        assertEquals(facility.getArea(), persisted().getArea());
        assertEquals(facility.getTimezone(), persisted().getTimezone());
    }

    @Test
    void migrationsAndEntityValidationSucceedOnPostgres() {
        assertEquals(7, jdbc.queryForObject(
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
    MvcResult whileFacilityLocked(Callable<MvcResult> request, Runnable beforeCommit) throws Exception {
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = new TransactionTemplate(transactionManager).execute(transaction -> {
                facilities.findByIdForUpdate(facility.getId()).orElseThrow();
                int holder = jdbc.queryForObject("select pg_backend_pid()", Integer.class);
                var response = executor.submit(request);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                boolean blocked = false;
                while (System.nanoTime() < deadline) {
                    blocked = Boolean.TRUE.equals(jdbc.queryForObject(
                            "select exists(select 1 from pg_stat_activity where ? = any(pg_blocking_pids(pid)))",
                            Boolean.class, holder));
                    if (blocked) break;
                    try { Thread.sleep(20); }
                    catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IllegalStateException(ex); }
                }
                assertTrue(blocked, "Request must wait on the facility lock");
                beforeCommit.run();
                return response;
            });
            assertNotNull(pending);
            return pending.get(10, TimeUnit.SECONDS);
        }
    }
}
