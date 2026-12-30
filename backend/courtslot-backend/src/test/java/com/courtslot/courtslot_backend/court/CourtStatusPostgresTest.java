package com.courtslot.courtslot_backend.court;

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
@Import(CourtStatusPostgresTest.FixedTime.class)
class CourtStatusPostgresTest {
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

    @Autowired com.courtslot.courtslot_backend.court.repo.CourtRepository courts;
    @Autowired com.courtslot.courtslot_backend.court.service.CourtService service;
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
                insert into bookings (id, customer_id, status, total_price, created_at, cancelled_at)
                values (?, ?, cast(? as booking_status), 20, ?, ?)
                """, id, customer.getId(), status, Timestamp.from(NOW.minusSeconds(86400)),
                status.equals("CANCELLED") ? Timestamp.from(NOW) : null);
        jdbc.update("""
                insert into booking_items (booking_id, court_id, starts_at, ends_at, item_price, is_active)
                values (?, ?, ?, ?, 20, ?)
                """, id, court, Timestamp.from(NOW.plusSeconds(startsInSeconds)),
                Timestamp.from(NOW.plusSeconds(endsInSeconds)), status.equals("CONFIRMED"));
        return id;
    }

    MvcResult changeStatus(String value) throws Exception {
        return mvc.perform(patch("/api/v1/court/{id}/status", courtId)
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + value + "\"}")).andReturn();
    }

    com.courtslot.courtslot_backend.court.model.Court persisted() {
        return courts.findById(courtId).orElseThrow();
    }

    @Test
    void ownerCanDeactivateReactivateAndRepeatWithoutRewriting() throws Exception {
        for (String target : new String[]{"INACTIVE", "ACTIVE"}) {
            var response = changeStatus(target).getResponse();
            assertEquals(200, response.getStatus());
            assertTrue(response.getContentAsString().contains(courtId.toString()));
            assertEquals(target, persisted().getStatus().name());
            Instant updatedAt = persisted().getUpdatedAt();
            assertEquals(200, changeStatus(target).getResponse().getStatus());
            assertEquals(updatedAt, persisted().getUpdatedAt());
        }
        assertEquals("Court 1", persisted().getName());
        assertEquals(facility.getId(), persisted().getFacility().getId());
        assertEquals(new java.math.BigDecimal("20.00"), persisted().getPricePerHour());
    }

    @ParameterizedTest
    @CsvSource({"CONFIRMED,-3600,1,409", "CONFIRMED,3600,7200,409",
            "CONFIRMED,-3600,0,200", "CONFIRMED,-7200,-3600,200", "CANCELLED,3600,7200,200"})
    void deactivationUsesExactConfirmedEndBoundaryAndPreservesHistory(String state, long start, long end, int expected) throws Exception {
        UUID bookingId = booking(courtId, state, start, end);
        var before = persisted();
        var response = changeStatus("INACTIVE").getResponse();
        assertEquals(expected, response.getStatus());
        assertEquals(expected == 200 ? "INACTIVE" : "ACTIVE", persisted().getStatus().name());
        assertEquals(state, jdbc.queryForObject("select status::text from bookings where id = ?", String.class, bookingId));
        assertEquals(new java.math.BigDecimal("20.00"), jdbc.queryForObject(
                "select total_price from bookings where id = ?", java.math.BigDecimal.class, bookingId));
        if (expected == 409) {
            assertTrue(response.getContentAsString().contains("Court deactivation not allowed"));
            assertEquals(before.getUpdatedAt(), persisted().getUpdatedAt());
        }
    }

    @Test
    void activeRequestsDoNotRunDeactivationGuardAndInactiveFacilityRemainsInactive() throws Exception {
        booking(courtId, "CONFIRMED", 3600, 7200);
        assertEquals(200, changeStatus("ACTIVE").getResponse().getStatus());
        jdbc.update("update courts set status = 'INACTIVE' where id = ?", courtId);
        jdbc.update("update facilities set status = 'INACTIVE' where id = ?", facility.getId());
        assertEquals(200, changeStatus("ACTIVE").getResponse().getStatus());
        assertEquals("ACTIVE", persisted().getStatus().name());
        assertEquals("INACTIVE", jdbc.queryForObject("select status::text from facilities where id = ?", String.class, facility.getId()));
    }

    @Test
    void repeatInactiveStillRejectsUnfinishedConfirmedBooking() throws Exception {
        jdbc.update("update courts set status = 'INACTIVE' where id = ?", courtId);
        booking(courtId, "CONFIRMED", 3600, 7200);
        assertEquals(409, changeStatus("INACTIVE").getResponse().getStatus());
        assertEquals("INACTIVE", persisted().getStatus().name());
    }

    @Test
    void bookingsOnAnotherCourtDoNotBlockDeactivation() throws Exception {
        booking(court(facility.getId(), 2), "CONFIRMED", 3600, 7200);
        assertEquals(200, changeStatus("INACTIVE").getResponse().getStatus());
    }

    @Test
    void authenticationRoleAndOwnershipAreRequiredBeforeWriting() throws Exception {
        var endpoint = "/api/v1/court/" + courtId + "/status";
        mvc.perform(patch(endpoint).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch(endpoint).header("Authorization", "Bearer invalid").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"INACTIVE\"}")).andExpect(status().isUnauthorized());
        for (Role role : new Role[]{Role.CUSTOMER, Role.OWNER}) {
            String foreignToken = tokens.generateAccessToken(new CustomUserDetails(user(role)));
            mvc.perform(patch(endpoint).header("Authorization", "Bearer " + foreignToken)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))
                    .andExpect(status().isForbidden());
        }
        // Even a customer who is stored as this facility's owner must fail the role check.
        jdbc.update("update app_users set role = 'CUSTOMER' where id = ?", owner.getId());
        owner = users.findById(owner.getId()).orElseThrow();
        mvc.perform(patch(endpoint).header("Authorization", "Bearer " + tokens.generateAccessToken(new CustomUserDetails(owner)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isForbidden());
        assertEquals("ACTIVE", persisted().getStatus().name());
    }

    @Test
    void serviceRoleAndOwnershipChecksCannotBeBypassed() {
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        var request = new com.courtslot.courtslot_backend.court.dto.request.CourtChangeStatusRequest(
                com.courtslot.courtslot_backend.court.model.CourtStatus.INACTIVE);
        try {
            for (String role : new String[]{"ROLE_CUSTOMER", "ROLE_OWNER"}) {
                context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        "caller", "unused", java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority(role))));
                org.springframework.security.core.context.SecurityContextHolder.setContext(context);
                UUID caller = role.equals("ROLE_CUSTOMER") ? owner.getId() : UUID.randomUUID();
                assertThrows(org.springframework.security.access.AccessDeniedException.class,
                        () -> service.changeStatus(request, courtId, caller));
            }
        } finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
        assertEquals("ACTIVE", persisted().getStatus().name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"status\":null}", "{\"status\":\"UNKNOWN\"}", "{", ""})
    void invalidStatusDoesNotWrite(String json) throws Exception {
        mvc.perform(patch("/api/v1/court/{id}/status", courtId).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isBadRequest());
        assertEquals("ACTIVE", persisted().getStatus().name());
    }

    @Test
    void missingCourtIs404AndMalformedIdIs400() throws Exception {
        mvc.perform(patch("/api/v1/court/{id}/status", UUID.randomUUID()).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").exists());
        mvc.perform(patch("/api/v1/court/not-a-uuid/status").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deactivationWaitsForFacilityThenCourtAndSeesConcurrentCommittedBooking() throws Exception {
        var response = whileFacilityLocked(() -> changeStatus("INACTIVE"), () -> {
            // This would time out if changeStatus held a court lock while waiting for the facility.
            jdbc.execute("set local lock_timeout = '2s'");
            courts.findByIdForUpdate(courtId).orElseThrow();
            booking(courtId, "CONFIRMED", 3600, 7200);
        });
        assertEquals(409, response.getResponse().getStatus());
        assertEquals("ACTIVE", persisted().getStatus().name());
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
