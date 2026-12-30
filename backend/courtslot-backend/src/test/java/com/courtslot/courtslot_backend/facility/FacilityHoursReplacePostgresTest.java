package com.courtslot.courtslot_backend.facility;

import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityHoursRequest;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.facility.service.FacilityService;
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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Timestamp;
import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.open-in-view=false", "app.bootstrap.admin.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(FacilityHoursReplacePostgresTest.FixedTime.class)
class FacilityHoursReplacePostgresTest {
    static final Instant NOW = Instant.parse("2026-12-21T10:30:00Z"); // Monday

    @TestConfiguration
    static class FixedTime {
        @Bean @Primary AdjustableClock testClock() { return new AdjustableClock(); }
    }

    static class AdjustableClock extends Clock {
        private Instant current = NOW;
        void set(Instant instant) { current = instant; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(current, zone); }
        @Override public Instant instant() { return current; }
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

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired FacilityRepository facilities;
    @Autowired CourtRepository courts;
    @Autowired AppUserRepository users;
    @Autowired TokenService tokens;
    @Autowired FacilityService service;
    @Autowired PlatformTransactionManager transactions;
    @Autowired AdjustableClock testClock;
    AppUser owner;
    AppUser customer;
    Facility facility;
    UUID courtId;
    String ownerToken;

    @BeforeEach
    void setup() {
        testClock.set(NOW);
        owner = user(Role.OWNER);
        customer = user(Role.CUSTOMER);
        ownerToken = token(owner);
        facility = facility(owner);
        courtId = court(facility.getId(), 1);
    }

    AppUser user(Role role) {
        return users.saveAndFlush(AppUser.builder().email(UUID.randomUUID() + "@example.com")
                .passwordHash("unused").role(role).build());
    }

    String token(AppUser user) { return "Bearer " + tokens.generateAccessToken(new CustomUserDetails(user)); }

    Facility facility(AppUser owner) {
        return facilities.saveAndFlush(Facility.builder().name(UUID.randomUUID().toString())
                .address("Hours replacement").area("Test").timezone("UTC").owner(owner).build());
    }

    UUID court(UUID facilityId, int number) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into courts (id, facility_id, name, number, sport_type, price_per_hour) values (?, ?, 'Test', ?, 'BADMINTON', 20)",
                id, facilityId, number);
        return id;
    }

    void hours(int day, String opens, String closes) { hours(facility.getId(), day, opens, closes); }

    void hours(UUID id, int day, String opens, String closes) {
        jdbc.update("insert into facility_hours (facility_id, day_of_week, opens_at, closes_at) values (?, ?, cast(? as time), cast(? as time))",
                id, day, opens, closes);
    }

    UUID booking(UUID court, String status, String start, String end) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into bookings (id, customer_id, status, total_price, created_at, cancelled_at)
                values (?, ?, cast(? as booking_status), 37.50, ?, ?)
                """, id, customer.getId(), status, Timestamp.from(NOW.minusSeconds(86400)),
                status.equals("CANCELLED") ? Timestamp.from(NOW) : null);
        jdbc.update("""
                insert into booking_items (booking_id, court_id, starts_at, ends_at, item_price, is_active)
                values (?, ?, ?, ?, 37.50, ?)
                """, id, court, Timestamp.from(Instant.parse(start)),
                Timestamp.from(Instant.parse(end)), status.equals("CONFIRMED"));
        return id;
    }

    String day(int day, String opens, String closes) {
        return "{\"dayOfWeek\":" + day + ",\"opensAt\":\"" + opens + "\",\"closesAt\":\"" + closes + "\"}";
    }

    ResultActions replace(String body) throws Exception { return replace(facility.getId(), ownerToken, body); }

    ResultActions replace(UUID id, String token, String body) throws Exception {
        var request = put("/api/v1/facility/{id}/hours", id).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) request.header("Authorization", token);
        return mvc.perform(request);
    }

    List<Map<String, Object>> snapshot() {
        return jdbc.queryForList("select * from facility_hours where facility_id = ? order by day_of_week", facility.getId());
    }

    List<FacilityHoursRequest> week(String open, String close) {
        return List.of(new FacilityHoursRequest((short) 1, LocalTime.parse(open), LocalTime.parse(close)));
    }

    void authenticate(Role role) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(owner.getId(), "unused",
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
        SecurityContextHolder.setContext(context);
    }

    @Test
    void createsReplacesAndClosesWholeWeekWithStableRetryAndReadback() throws Exception {
        String initial = "[" + day(3, "09:00:00.123456", "18:00:00.654321") + "," + day(1, "08:00", "20:00") + "]";
        replace(initial).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[*].dayOfWeek", contains(1, 2, 3, 4, 5, 6, 7)))
                .andExpect(jsonPath("$[1].open").value(false))
                .andExpect(jsonPath("$[2].opensAt").value("09:00:00.123456"));
        var before = snapshot();
        replace(initial).andExpect(status().isOk());
        assertEquals(before, snapshot());
        Object mondayId = before.getFirst().get("id");
        String changed = "[" + day(1, "07:00", "21:00") + "," + day(5, "07:00", "21:00") + "]";
        String response = replace(changed).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(mondayId, snapshot().getFirst().get("id"));
        mvc.perform(get("/api/v1/facility/{id}/hours", facility.getId())).andExpect(content().json(response));
        replace("[]").andExpect(status().isOk()).andExpect(jsonPath("$[*].open", everyItem(is(false))));
        assertTrue(snapshot().isEmpty());
    }

    @Test
    void ownerCanManageInactiveFacilityWithoutChangingPublicVisibilityOrOtherFacilities() throws Exception {
        Facility other = facility(user(Role.OWNER));
        hours(other.getId(), 1, "09:00", "17:00");
        var otherBefore = jdbc.queryForList("select * from facility_hours where facility_id = ?", other.getId());
        facility.deactivate();
        facilities.saveAndFlush(facility);
        replace("[" + day(1, "08:00", "20:00") + "]").andExpect(status().isOk());
        mvc.perform(get("/api/v1/facility/{id}/hours", facility.getId())).andExpect(status().isNotFound());
        assertEquals(otherBefore, jdbc.queryForList("select * from facility_hours where facility_id = ?", other.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "{}", "[null]", "[{}]", "[{\"dayOfWeek\":1,\"opensAt\":\"08:00\"}]",
            "[{\"dayOfWeek\":null,\"opensAt\":\"08:00\",\"closesAt\":\"20:00\"}]", "not-json",
            "[{\"dayOfWeek\":1.5,\"opensAt\":\"08:00\",\"closesAt\":\"20:00\"}]",
            "[{\"dayOfWeek\":\"1\",\"opensAt\":\"08:00\",\"closesAt\":\"20:00\"}]",
            "[{\"dayOfWeek\":1,\"opensAt\":[8,0],\"closesAt\":\"20:00\"}]"})
    void rejectsMissingAndMalformedInputWithoutWrites(String body) throws Exception {
        hours(1, "08:00", "20:00");
        var before = snapshot();
        replace(body).andExpect(status().isBadRequest());
        assertEquals(before, snapshot());
    }

    @ParameterizedTest
    @CsvSource({"0,08:00,20:00", "8,08:00,20:00", "1,20:00,08:00", "1,08:00,08:00",
            "1,08:00,24:00", "1,invalid,20:00", "1,08:00:00.123456789,20:00",
            "1,08:00,20:00:00.000000001", "1,08:00Z,20:00", "1,2026-12-21T08:00:00,20:00"})
    void rejectsInvalidDayTimesAndPrecision(int weekday, String open, String close) throws Exception {
        hours(1, "08:00", "20:00");
        var before = snapshot();
        replace("[" + day(weekday, open, close) + "]").andExpect(status().isBadRequest());
        assertEquals(before, snapshot());
    }

    @Test
    void rejectsDuplicateDaysAndTooManyEntriesBeforeAnyWrites() throws Exception {
        hours(1, "08:00", "20:00");
        var before = snapshot();
        replace("[" + day(1, "09:00", "17:00") + "," + day(1, "10:00", "18:00") + "]")
                .andExpect(status().isBadRequest());
        replace("[" + String.join(",", java.util.Collections.nCopies(8, day(1, "08:00", "20:00"))) + "]")
                .andExpect(status().isBadRequest());
        assertEquals(before, snapshot());
    }

    @Test
    void enforcesHttpOwnershipAndServiceRoleAndValidation() throws Exception {
        hours(1, "08:00", "20:00");
        var before = snapshot();
        replace(facility.getId(), null, "[]").andExpect(status().isUnauthorized());
        replace(facility.getId(), "Bearer invalid", "[]").andExpect(status().isUnauthorized());
        replace(facility.getId(), token(customer), "[]").andExpect(status().isForbidden());
        replace(facility.getId(), token(user(Role.OWNER)), "[]").andExpect(status().isForbidden());
        replace(UUID.randomUUID(), ownerToken, "[]").andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/facility/bad-id/hours").header("Authorization", ownerToken)
                .contentType(MediaType.APPLICATION_JSON).content("[]")).andExpect(status().isBadRequest());
        try {
            authenticate(Role.CUSTOMER);
            assertThrows(AccessDeniedException.class, () -> service.replaceFacilityHours(facility.getId(), List.of(), owner.getId()));
            authenticate(Role.OWNER);
            assertThrows(AccessDeniedException.class, () -> service.replaceFacilityHours(facility.getId(), List.of(), UUID.randomUUID()));
            assertThrows(com.courtslot.courtslot_backend.exception.InvalidFacilityHoursException.class,
                    () -> service.replaceFacilityHours(facility.getId(), week("20:00", "08:00"), owner.getId()));
        } finally { SecurityContextHolder.clearContext(); }
        assertEquals(before, snapshot());
    }

    @ParameterizedTest
    @CsvSource({"CONFIRMED,10:00:00,11:00:00,409", "CONFIRMED,12:00:00,13:00:00,409",
            "CONFIRMED,09:30:00,10:30:00,200", "CONFIRMED,08:00:00,09:00:00,200", "CANCELLED,12:00:00,13:00:00,200"})
    void closureProtectsOnlyUnfinishedConfirmedBookings(String state, String start, String end, int expected) throws Exception {
        hours(1, "08:00", "20:00");
        UUID secondCourt = court(facility.getId(), 2);
        jdbc.update("update courts set status = 'INACTIVE' where id = ?", secondCourt);
        UUID booking = booking(secondCourt, state, "2026-12-21T" + start + "Z", "2026-12-21T" + end + "Z");
        var bookingBefore = jdbc.queryForMap("select * from bookings where id = ?", booking);
        var before = snapshot();
        replace("[]").andExpect(status().is(expected));
        if (expected == 409) assertEquals(before, snapshot());
        else assertTrue(snapshot().isEmpty());
        assertEquals(bookingBefore, jdbc.queryForMap("select * from bookings where id = ?", booking));
    }

    @ParameterizedTest
    @CsvSource({"10:00,11:00,200", "09:00,12:00,200", "07:00,21:00,200",
            "10:01,20:00,409", "08:00,10:59,409", "08:30,20:00,409"})
    void validatesContainmentAndChangedOpeningGrid(String open, String close, int expected) throws Exception {
        hours(1, "08:00", "20:00");
        hours(2, "08:00", "20:00");
        UUID id = booking(courtId, "CONFIRMED", "2026-12-21T10:00:00Z", "2026-12-21T11:00:00Z");
        var before = snapshot();
        var bookingBefore = jdbc.queryForMap("select * from bookings where id = ?", id);
        replace("[" + day(1, open, close) + "," + day(3, "09:00", "17:00") + "]").andExpect(status().is(expected));
        if (expected == 409) assertEquals(before, snapshot());
        assertEquals(bookingBefore, jdbc.queryForMap("select * from bookings where id = ?", id));
    }

    @Test
    void unchangedOpeningDoesNotRetroactivelyApplyGridAndOtherFacilityBookingsDoNotBlock() throws Exception {
        hours(1, "08:00", "20:00");
        booking(courtId, "CONFIRMED", "2026-12-21T10:15:00Z", "2026-12-21T11:15:00Z");
        Facility other = facility(owner);
        booking(court(other.getId(), 1), "CONFIRMED", "2026-12-21T19:00:00Z", "2026-12-21T20:00:00Z");
        replace("[" + day(1, "08:00", "12:00") + "]").andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({"Asia/Bangkok,2026-12-27T23:00:00Z,2026-12-28T00:00:00Z,06:00,07:00",
            "Australia/Sydney,2027-04-04T00:00:00Z,2027-04-04T01:00:00Z,10:00,12:00",
            "UTC,2026-12-28T06:00:00Z,2026-12-28T07:00:00Z,06:00,07:00"})
    void usesFacilityLocalDateAndExactInstants(String zone, String start, String end, String open, String close) throws Exception {
        facility.changeTimezone(zone);
        facilities.saveAndFlush(facility);
        int weekday = Instant.parse(start).atZone(ZoneId.of(zone)).getDayOfWeek().getValue();
        hours(weekday, open, close);
        booking(courtId, "CONFIRMED", start, end);
        replace("[" + day(weekday, open, close) + "]").andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({"2027-04-03T16:00:00Z,2027-04-03T17:00:00Z,02:30,05:00",
            "2027-04-03T14:00:00Z,2027-04-03T15:00:00Z,00:00,02:30",
            "2027-10-02T17:00:00Z,2027-10-02T18:00:00Z,02:30,06:00",
            "2027-10-02T14:00:00Z,2027-10-02T15:00:00Z,00:00,02:30"})
    void rejectsAmbiguousOrNonexistentBoundaries(String start, String end, String open, String close) throws Exception {
        facility.changeTimezone("Australia/Sydney");
        facilities.saveAndFlush(facility);
        hours(7, "00:00", "23:00");
        booking(courtId, "CONFIRMED", start, end);
        var before = snapshot();
        replace("[" + day(7, open, close) + "]").andExpect(status().isConflict());
        assertEquals(before, snapshot());
    }

    @Test
    void repeatedInteriorHourUsesElapsedGridAndProtectsMultipleDatesOfWeekday() throws Exception {
        facility.changeTimezone("Australia/Sydney");
        facilities.saveAndFlush(facility);
        hours(7, "00:00", "06:00");
        // 02:00 DST -> 02:00 standard time: distinct instants despite identical local times.
        booking(courtId, "CONFIRMED", "2027-04-03T15:00:00Z", "2027-04-03T16:00:00Z");
        booking(courtId, "CONFIRMED", "2027-04-10T16:00:00Z", "2027-04-10T17:00:00Z");
        replace("[" + day(7, "01:00", "05:00") + "]").andExpect(status().isOk());
        var before = snapshot();
        replace("[" + day(7, "01:30", "05:00") + "]").andExpect(status().isConflict());
        assertEquals(before, snapshot());
    }

    @Test
    void ongoingBookingAcrossDstTransitionRemainsProtected() throws Exception {
        facility.changeTimezone("Australia/Sydney");
        facilities.saveAndFlush(facility);
        hours(7, "00:00", "06:00");
        testClock.set(Instant.parse("2027-04-03T16:00:00Z"));
        booking(courtId, "CONFIRMED", "2027-04-03T15:30:00Z", "2027-04-03T16:30:00Z");
        replace("[" + day(7, "00:00", "03:00") + "]").andExpect(status().isOk());
        var before = snapshot();
        replace("[]").andExpect(status().isConflict());
        assertEquals(before, snapshot());
    }

    @Test
    void rejectsCrossLocalDateBookingWithoutLosingItsHistory() throws Exception {
        hours(1, "00:00", "23:59");
        UUID id = booking(courtId, "CONFIRMED", "2026-12-21T23:00:00Z", "2026-12-22T01:00:00Z");
        var before = snapshot();
        replace("[" + day(1, "00:00", "23:59") + "," + day(2, "00:00", "23:59") + "]")
                .andExpect(status().isConflict());
        assertEquals(before, snapshot());
        assertEquals("CONFIRMED", jdbc.queryForObject("select status::text from bookings where id = ?", String.class, id));
    }

    @Test
    void failedTransactionAfterFlushRestoresUpdatedInsertedAndDeletedHours() {
        hours(1, "08:00", "20:00");
        hours(2, "08:00", "20:00");
        var before = snapshot();
        try {
            authenticate(Role.OWNER);
            assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                service.replaceFacilityHours(facility.getId(), List.of(
                        new FacilityHoursRequest((short) 1, LocalTime.of(9, 0), LocalTime.of(18, 0)),
                        new FacilityHoursRequest((short) 3, LocalTime.of(10, 0), LocalTime.of(17, 0))), owner.getId());
                // Service already flushed real INSERT/UPDATE/DELETE; same transaction has not committed.
                var changed = snapshot();
                assertNotEquals(before, changed);
                assertEquals(List.of(1, 3), changed.stream().map(row -> ((Number) row.get("day_of_week")).intValue()).toList());
                throw new IllegalStateException("Injected failure after flush, before commit");
            }));
        } finally { SecurityContextHolder.clearContext(); }
        assertEquals(before, snapshot());
    }

    @Test
    void postgresIndependentlyEnforcesWeekdayUniquenessAndIntervalConstraints() {
        hours(1, "08:00", "20:00");
        var before = snapshot();
        assertThrows(DataIntegrityViolationException.class, () -> hours(1, "09:00", "18:00"));
        assertThrows(DataIntegrityViolationException.class, () -> hours(0, "08:00", "20:00"));
        assertThrows(DataIntegrityViolationException.class, () -> hours(8, "08:00", "20:00"));
        assertThrows(DataIntegrityViolationException.class, () -> hours(2, "20:00", "08:00"));
        assertThrows(DataIntegrityViolationException.class, () -> hours(2, "08:00", "08:00"));
        assertThrows(DataIntegrityViolationException.class, () -> hours(2, null, "20:00"));
        assertEquals(before, snapshot());
    }

    // Real database lock observation; test writers stand in for the not-yet-implemented booking service.
    void awaitBlockedBy(int holder) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (Boolean.TRUE.equals(jdbc.queryForObject(
                    "select exists(select 1 from pg_stat_activity where ? = any(pg_blocking_pids(pid)))", Boolean.class, holder))) return;
            try { Thread.sleep(20); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IllegalStateException(ex); }
        }
        fail("Expected actual PostgreSQL lock wait");
    }

    int backendPid() { return jdbc.queryForObject("select pg_backend_pid()", Integer.class); }

    @Test
    void bookingWriterFirstMakesWaitingReplacementSeeCommittedBookingAndLocksFacilityFirst() throws Exception {
        hours(1, "08:00", "20:00");
        var before = snapshot();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = new TransactionTemplate(transactions).execute(tx -> {
                facilities.findByIdForUpdate(facility.getId()).orElseThrow();
                int holder = backendPid();
                var request = executor.submit(() -> replace("[]").andReturn());
                awaitBlockedBy(holder);
                // NOWAIT proves the waiting PUT has not locked the child before its parent.
                jdbc.queryForList("select id from courts where id = ? for update nowait", courtId);
                booking(courtId, "CONFIRMED", "2026-12-21T12:00:00Z", "2026-12-21T13:00:00Z");
                return request;
            });
            assertNotNull(pending);
            assertEquals(409, pending.get(15, TimeUnit.SECONDS).getResponse().getStatus());
        }
        assertEquals(before, snapshot());
    }

    @Test
    void replacementFirstMakesWaitingBookingWriterRevalidateAndReject() throws Exception {
        hours(1, "08:00", "20:00");
        try (var executor = Executors.newSingleThreadExecutor()) {
            authenticate(Role.OWNER);
            var pending = new TransactionTemplate(transactions).execute(tx -> {
                service.replaceFacilityHours(facility.getId(), week("08:00", "11:00"), owner.getId());
                int holder = backendPid();
                var writer = executor.submit(() -> new TransactionTemplate(transactions).execute(writerTx -> {
                    facilities.findByIdForUpdate(facility.getId()).orElseThrow();
                    courts.findByIdForUpdate(courtId).orElseThrow();
                    // Representative writer revalidates the requested 12:00-13:00 interval after locks.
                    boolean fits = Boolean.TRUE.equals(jdbc.queryForObject("""
                            select exists(select 1 from facility_hours where facility_id = ? and day_of_week = 1
                            and opens_at <= time '12:00' and closes_at >= time '13:00')
                            """, Boolean.class, facility.getId()));
                    if (fits) booking(courtId, "CONFIRMED", "2026-12-21T12:00:00Z", "2026-12-21T13:00:00Z");
                    return fits;
                }));
                awaitBlockedBy(holder);
                return writer;
            });
            assertNotNull(pending);
            assertEquals(false, pending.get(15, TimeUnit.SECONDS));
        } finally { SecurityContextHolder.clearContext(); }
        assertEquals(0, jdbc.queryForObject("select count(*) from booking_items where court_id = ?", Integer.class, courtId));
    }

    @Test
    void concurrentReplacementsSerializeWithoutMixedWeekAndOtherFacilityRemainsIndependent() throws Exception {
        hours(1, "08:00", "20:00");
        Facility other = facility(owner);
        try (var executor = Executors.newFixedThreadPool(2)) {
            authenticate(Role.OWNER);
            var pending = new TransactionTemplate(transactions).execute(tx -> {
                service.replaceFacilityHours(facility.getId(), week("09:00", "18:00"), owner.getId());
                int holder = backendPid();
                var same = executor.submit(() -> replace("[" + day(2, "10:00", "17:00") + "]").andReturn());
                awaitBlockedBy(holder);
                var independent = executor.submit(() -> replace(other.getId(), ownerToken, "[]").andReturn());
                try { assertEquals(200, independent.get(10, TimeUnit.SECONDS).getResponse().getStatus()); }
                catch (Exception ex) { throw new IllegalStateException(ex); }
                return same;
            });
            assertNotNull(pending);
            assertEquals(200, pending.get(15, TimeUnit.SECONDS).getResponse().getStatus());
        } finally { SecurityContextHolder.clearContext(); }
        assertEquals(1, snapshot().size());
        assertEquals(2, ((Number) snapshot().getFirst().get("day_of_week")).intValue());
    }

    @Test
    void acquiresCourtLocksInDeterministicUuidOrder() throws Exception {
        court(facility.getId(), 2);
        court(facility.getId(), 3);
        var ids = courts.findIdsByFacilityId(facility.getId()).stream().sorted().toList();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = new TransactionTemplate(transactions).execute(tx -> {
                // Deliberate child-only lock probe, not a representative scheduling writer.
                jdbc.queryForList("select id from courts where id = ? for update", ids.getFirst());
                int holder = backendPid();
                var request = executor.submit(() -> replace("[]").andReturn());
                awaitBlockedBy(holder);
                // While PUT waits for the first child, it must not hold any later child lock.
                for (UUID later : ids.subList(1, ids.size())) {
                    jdbc.queryForList("select id from courts where id = ? for update nowait", later);
                }
                return request;
            });
            assertNotNull(pending);
            assertEquals(200, pending.get(15, TimeUnit.SECONDS).getResponse().getStatus());
        }
    }
}
