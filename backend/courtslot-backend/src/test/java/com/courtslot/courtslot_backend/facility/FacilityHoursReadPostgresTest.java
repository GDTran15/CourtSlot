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
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.open-in-view=false", "app.bootstrap.admin.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class FacilityHoursReadPostgresTest {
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
    @Autowired PlatformTransactionManager transactions;
    @Autowired FacilityRepository facilities;
    @Autowired AppUserRepository users;
    @Autowired TokenService tokens;
    AppUser owner;
    Facility facility;

    @BeforeEach
    void setUp() {
        owner = user(Role.OWNER);
        facility = facility(owner);
    }

    AppUser user(Role role) {
        return users.saveAndFlush(AppUser.builder().email(UUID.randomUUID() + "@example.com")
                .passwordHash("unused").role(role).build());
    }

    Facility facility(AppUser facilityOwner) {
        return facilities.saveAndFlush(Facility.builder().name(UUID.randomUUID().toString())
                .address("Hours test").area("Sydney").timezone("Australia/Sydney").owner(facilityOwner).build());
    }

    String token(AppUser user) {
        return "Bearer " + tokens.generateAccessToken(new CustomUserDetails(user));
    }

    void hours(UUID id, int day, String opens, String closes) {
        jdbc.update("""
                insert into facility_hours (facility_id, day_of_week, opens_at, closes_at)
                values (?, ?, cast(? as time), cast(? as time))
                """, id, day, opens, closes);
    }

    ResultActions read(UUID id) throws Exception {
        return mvc.perform(get("/api/v1/facility/{id}/hours", id));
    }

    void assertWeek(ResultActions response) throws Exception {
        response.andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[*].dayOfWeek", contains(1, 2, 3, 4, 5, 6, 7)))
                .andExpect(jsonPath("$[*].date").doesNotExist());
    }

    void assertClosed(ResultActions response, int index) throws Exception {
        response.andExpect(jsonPath("$[" + index + "].open").value(false))
                .andExpect(jsonPath("$[" + index + "]", hasEntry(is("opensAt"), nullValue())))
                .andExpect(jsonPath("$[" + index + "]", hasEntry(is("closesAt"), nullValue())));
    }

    @Test
    void publicReadCannotMixActiveStatusWithHoursWrittenAfterDeactivation() throws Exception {
        UUID id = facility.getId();
        hours(id, 1, "08:00", "20:00");
        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = new TransactionTemplate(transactions).execute(tx -> {
                // Pause the hours SELECT after the public status check.
                jdbc.execute("lock table facility_hours in access exclusive mode");
                int holder = jdbc.queryForObject("select pg_backend_pid()", Integer.class);
                var reader = executor.submit(() -> read(id));
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                while (!Boolean.TRUE.equals(jdbc.queryForObject(
                        "select exists(select 1 from pg_stat_activity where ? = any(pg_blocking_pids(pid)))",
                        Boolean.class, holder))) {
                    if (System.nanoTime() >= deadline) throw new AssertionError("Reader never reached the hours query");
                    java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
                }
                jdbc.update("update facilities set status='INACTIVE' where id=?", id);
                jdbc.update("update facility_hours set opens_at='12:00' where facility_id=?", id);
                return reader;
            });
            pending.get(10, TimeUnit.SECONDS).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].opensAt").value("08:00:00"));
        }
        read(id).andExpect(status().isNotFound());
    }

    @Test
    void partialWeekIsOrderedScopedAndReadOnly() throws Exception {
        hours(facility.getId(), 7, "10:00", "18:00");
        hours(facility.getId(), 1, "08:00", "20:00");
        Facility other = facility(user(Role.OWNER));
        hours(other.getId(), 2, "07:00", "22:00");
        var beforeHours = jdbc.queryForList("select * from facility_hours order by id");
        var beforeFacility = jdbc.queryForMap("select * from facilities where id = ?", facility.getId());

        var response = read(facility.getId());
        assertWeek(response);
        response.andExpect(jsonPath("$[0].open").value(true))
                .andExpect(jsonPath("$[0].opensAt").value("08:00:00"))
                .andExpect(jsonPath("$[0].closesAt").value("20:00:00"))
                .andExpect(jsonPath("$[6].open").value(true))
                .andExpect(jsonPath("$[6].opensAt").value("10:00:00"))
                .andExpect(jsonPath("$[6].closesAt").value("18:00:00"));
        for (int i = 1; i < 6; i++) assertClosed(response, i);
        assertEquals(beforeHours, jdbc.queryForList("select * from facility_hours order by id"));
        assertEquals(beforeFacility, jdbc.queryForMap("select * from facilities where id = ?", facility.getId()));
    }

    @Test
    void noRowsMeansAllClosedWithoutInsertingDefaults() throws Exception {
        var response = read(facility.getId());
        assertWeek(response);
        for (int i = 0; i < 7; i++) assertClosed(response, i);
        assertEquals(0, jdbc.queryForObject("select count(*) from facility_hours where facility_id = ?",
                Integer.class, facility.getId()));
    }

    @Test
    void newlyCreatedFacilityReadsAsClosed() throws Exception {
        String location = mvc.perform(post("/api/v1/facility")
                        .header("Authorization", token(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New hours facility","address":"New address","area":"Bangkok","timezone":"Asia/Bangkok"}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
        UUID id = UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
        var response = read(id);
        assertWeek(response);
        for (int i = 0; i < 7; i++) assertClosed(response, i);
    }

    @Test
    void allSevenStoredDaysAreOpen() throws Exception {
        for (int day = 7; day >= 1; day--) hours(facility.getId(), day, "06:30", "23:45");
        var response = read(facility.getId());
        assertWeek(response);
        response.andExpect(jsonPath("$[*].open", everyItem(is(true))))
                .andExpect(jsonPath("$[*].opensAt", everyItem(is("06:30:00"))))
                .andExpect(jsonPath("$[*].closesAt", everyItem(is("23:45:00"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"UTC", "Asia/Bangkok", "Australia/Sydney"})
    void preservesLocalTimesAndPrecisionRegardlessOfTimezone(String timezone) throws Exception {
        facility.setTimezone(timezone);
        facilities.saveAndFlush(facility);
        hours(facility.getId(), 1, "08:15:12.123456", "20:45:34.654321");
        read(facility.getId()).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].opensAt").value("08:15:12.123456"))
                .andExpect(jsonPath("$[0].closesAt").value("20:45:34.654321"));
    }

    @Test
    void missingAndInactiveFacilitiesHaveSameGenericNotFoundResponse() throws Exception {
        hours(facility.getId(), 1, "08:00", "20:00");
        facility.setStatus(FacilityStatus.INACTIVE);
        facilities.saveAndFlush(facility);
        for (UUID id : new UUID[]{UUID.randomUUID(), facility.getId()}) {
            for (String authorization : new String[]{"", token(owner), token(user(Role.CUSTOMER))}) {
                var request = get("/api/v1/facility/{id}/hours", id);
                if (!authorization.isEmpty()) request.header("Authorization", authorization);
                mvc.perform(request).andExpect(status().isNotFound())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.detail").value("Facility not found"));
            }
        }
    }

    @Test
    void malformedIdReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/v1/facility/not-a-uuid/hours")).andExpect(status().isBadRequest());
    }

    @Test
    void customerAndUnrelatedOwnerCanReadActiveHours() throws Exception {
        for (Role role : new Role[]{Role.CUSTOMER, Role.OWNER}) {
            assertWeek(mvc.perform(get("/api/v1/facility/{id}/hours", facility.getId())
                    .header("Authorization", token(user(role)))));
        }
    }

    @Test
    void publicHoursMatcherDoesNotExposeOwnerListOrMutations() throws Exception {
        mvc.perform(get("/api/v1/facility/owner/facilities")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/facility/owner/facilities")
                        .header("Authorization", token(user(Role.CUSTOMER))))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/facility/{id}/status", facility.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/facility/{id}/hours", facility.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isUnauthorized());
        assertEquals(FacilityStatus.ACTIVE, facilities.findById(facility.getId()).orElseThrow().getStatus());
    }
}
