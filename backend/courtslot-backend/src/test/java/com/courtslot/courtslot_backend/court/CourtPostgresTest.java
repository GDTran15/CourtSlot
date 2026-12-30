package com.courtslot.courtslot_backend.court;

import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.model.SportType;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.court.service.CourtService;
import com.courtslot.courtslot_backend.exception.GlobalHandlerException;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.open-in-view=false", "app.bootstrap.admin.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class CourtPostgresTest {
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
    @Autowired AppUserRepository users;
    @Autowired CourtRepository courts;
    @Autowired CourtService service;
    @Autowired TokenService tokens;
    @Autowired GlobalHandlerException handler;
    AppUser owner;
    Facility facility;
    String token;

    @BeforeEach
    void setup() {
        owner = user(Role.OWNER);
        token = token(owner);
        facility = facility(owner);
    }

    AppUser user(Role role) {
        return users.saveAndFlush(AppUser.builder().email(UUID.randomUUID() + "@example.com")
                .passwordHash("unused").role(role).build());
    }

    String token(AppUser user) { return tokens.generateAccessToken(new CustomUserDetails(user)); }

    Facility facility(AppUser user) {
        return facilities.saveAndFlush(Facility.builder().name(UUID.randomUUID().toString())
                .address("Test address").area("Sydney").timezone("Australia/Sydney").owner(user).build());
    }

    String body(int number, String price) {
        return "{\"name\":\"Court\",\"number\":" + number
                + ",\"sportType\":\"BADMINTON\",\"pricePerHour\":" + price + "}";
    }

    long count() {
        return jdbc.queryForObject("select count(*) from courts where facility_id = ?", Long.class, facility.getId());
    }

    String create(int number, String price) throws Exception {
        return mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                        .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body(number, price)))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
    }

    @Test
    void creationLocationIsUsablePublicDetailAndZeroIsAllowed() throws Exception {
        String location = create(1, "0");
        assertNotNull(location);
        assertTrue(URI.create(location).getPath().startsWith("/api/v1/court/"));
        mvc.perform(get(URI.create(location))).andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(1)).andExpect(jsonPath("$.price").value(0));
        assertEquals(1, count());
    }

    @Test
    void anonymousCustomerAndForeignOwnerCannotCreate() throws Exception {
        var request = body(1, "20");
        mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                .header("Authorization", "Bearer " + token(user(Role.OWNER)))
                .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isForbidden());
        // Even a CUSTOMER linked as facility owner must not pass the role guard.
        jdbc.update("update app_users set role = 'CUSTOMER' where id = ?", owner.getId());
        owner = users.findById(owner.getId()).orElseThrow();
        mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                .header("Authorization", "Bearer " + token(owner))
                .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isForbidden());
        assertEquals(0, count());
    }

    @Test
    void serviceAlsoRejectsCustomerRole() {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken("customer", "unused",
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
        SecurityContextHolder.setContext(context);
        try {
            assertThrows(AccessDeniedException.class, () -> service.createCourt(
                    new CourtRequest("Court", 1, SportType.BADMINTON, BigDecimal.TEN), owner.getId(), facility.getId()));
            assertEquals(0, count());
        } finally { SecurityContextHolder.clearContext(); }
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "10000000000", "1.001", "null"})
    void invalidPricesDoNotInsert(String price) throws Exception {
        mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body(1, price)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.pricePerHour").exists());
        assertEquals(0, count());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void nonPositiveNumbersDoNotInsert(int number) throws Exception {
        mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body(number, "20")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.number").exists());
        assertEquals(0, count());
    }

    @Test
    void nameBoundsAndMaximumPriceMatchDatabase() throws Exception {
        for (String name : List.of(" ", "a".repeat(256))) {
            mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                    .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                    .content(body(1, "20").replace("\"Court\"", "\"" + name + "\"")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.name").exists());
        }
        assertEquals(0, count());
        mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(body(1, "9999999999.99").replace("\"Court\"", "\"" + "a".repeat(255) + "\"")))
                .andExpect(status().isCreated());
        assertEquals(new BigDecimal("9999999999.99"), jdbc.queryForObject(
                "select price_per_hour from courts where facility_id = ?", BigDecimal.class, facility.getId()));
    }

    @Test
    void missingFacilityIs404AndInactiveListRemainsDistinct() throws Exception {
        UUID missing = UUID.randomUUID();
        mvc.perform(get("/api/v1/court/facility/{id}", missing)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/court/facility/{id}", missing)
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body(1, "20")))
                .andExpect(status().isNotFound());
        jdbc.update("update facilities set status = 'INACTIVE' where id = ?", facility.getId());
        mvc.perform(get("/api/v1/court/facility/{id}", facility.getId())).andExpect(status().isBadRequest());
        assertEquals(0, count());
    }

    @Test
    void publicReadsHideInactiveCourtsAndFacilities() throws Exception {
        String location = create(1, "20");
        mvc.perform(get("/api/v1/court/facility/{id}", facility.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        jdbc.update("update courts set status = 'INACTIVE' where facility_id = ?", facility.getId());
        mvc.perform(get(URI.create(location))).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Court not found"));
        mvc.perform(get("/api/v1/court/facility/{id}", facility.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        jdbc.update("update courts set status = 'ACTIVE' where facility_id = ?", facility.getId());
        jdbc.update("update facilities set status = 'INACTIVE' where id = ?", facility.getId());
        mvc.perform(get(URI.create(location))).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Court not found"));
        mvc.perform(get("/api/v1/court/{id}", UUID.randomUUID())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Court not found"));
    }

    @Test
    void concurrentDuplicateCreatesReturnOne201AndRemaining409() throws Exception {
        int requests = 6;
        var ready = new CountDownLatch(requests);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(requests)) {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
                    return mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                            .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                            .content(body(1, "20"))).andReturn().getResponse().getStatus();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (var result : results) statuses.add(result.get(20, TimeUnit.SECONDS));
            assertEquals(1, statuses.stream().filter(code -> code == 201).count());
            assertEquals(requests - 1, statuses.stream().filter(code -> code == 409).count());
        }
        assertEquals(1, count());
        Facility other = facility(owner);
        mvc.perform(post("/api/v1/court/facility/{id}", other.getId())
                .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body(1, "20")))
                .andExpect(status().isCreated());
    }

    @Test
    void actualPostgresUniqueViolationMapsTo409AndRollsBackInsert() throws Exception {
        create(1, "20");
        // Bypass the precheck to exercise the database fallback used by other/racing writers.
        var duplicate = Court.builder().facility(facility).name("Duplicate").number(1)
                .sportType(SportType.BADMINTON).pricePerHour(BigDecimal.TEN).build();
        var failure = assertThrows(DataIntegrityViolationException.class, () -> courts.saveAndFlush(duplicate));
        assertEquals(409, handler.handleDataIntegrityViolation(failure).getStatusCode().value());
        assertEquals(1, count());
        var unrelated = new DataIntegrityViolationException("unrelated constraint");
        assertSame(unrelated, assertThrows(DataIntegrityViolationException.class,
                () -> handler.handleDataIntegrityViolation(unrelated)));
    }
}
