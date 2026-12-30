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
class CourtUpdatePostgresTest {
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

    UUID court(int number) throws Exception {
        String location = create(number, "20");
        return UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
    }

    org.springframework.test.web.servlet.ResultActions update(UUID id, String bearer, String body) throws Exception {
        var request = put("/api/v1/court/{id}", id).contentType(MediaType.APPLICATION_JSON).content(body);
        if (bearer != null) request.header("Authorization", "Bearer " + bearer);
        return mvc.perform(request);
    }

    @Test
    void ownerUpdatesAllFieldsKeepsNumberAndPreservesBookingSnapshot() throws Exception {
        UUID id = court(1);
        UUID booking = UUID.randomUUID();
        jdbc.update("insert into bookings (id, customer_id, status, total_price) values (?, ?, 'CONFIRMED', 20)",
                booking, user(Role.CUSTOMER).getId());
        jdbc.update("insert into booking_items (booking_id, court_id, starts_at, ends_at, item_price) "
                + "values (?, ?, now() + interval '2 days', now() + interval '2 days 1 hour', 20)", booking, id);
        update(id, token, body(1, "0").replace("Court", "Updated").replace("BADMINTON", "PICKLEBALL"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated"))
                .andExpect(jsonPath("$.price").value(0));
        var saved = courts.findById(id).orElseThrow();
        assertEquals(SportType.PICKLEBALL, saved.getSportType());
        assertEquals(facility.getId(), saved.getFacility().getId());
        assertEquals(new BigDecimal("20.00"), jdbc.queryForObject("select total_price from bookings where id = ?", BigDecimal.class, booking));
        update(id, token, body(5, "9999999999.99")).andExpect(status().isOk());
        assertEquals(5, courts.findById(id).orElseThrow().getNumber());
    }

    @Test
    void rejectsAnonymousWrongRoleAndOtherOwnerWithoutWrites() throws Exception {
        UUID id = court(1);
        update(id, null, body(2, "30")).andExpect(status().isUnauthorized());
        update(id, token(user(Role.CUSTOMER)), body(2, "30")).andExpect(status().isForbidden());
        update(id, token(user(Role.OWNER)), body(2, "30")).andExpect(status().isForbidden());
        assertEquals(1, courts.findById(id).orElseThrow().getNumber());
        assertEquals(new BigDecimal("20.00"), courts.findById(id).orElseThrow().getPricePerHour());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "10000000000", "1.001", "null"})
    void invalidPriceReturnsFieldErrorAndDoesNotWrite(String price) throws Exception {
        UUID id = court(1);
        update(id, token, body(2, price)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.pricePerHour").exists());
        assertEquals(1, courts.findById(id).orElseThrow().getNumber());
    }

    @Test
    void invalidFieldsMalformedRequestsAndMissingResources() throws Exception {
        UUID id = court(1);
        for (String invalid : List.of("{}", "{", body(0, "20"), body(1, "20").replace("Court", " "),
                body(1, "20").replace("Court", "a".repeat(256)), body(1, "20").replace("BADMINTON", "INVALID"))) {
            update(id, token, invalid).andExpect(status().isBadRequest());
        }
        update(UUID.randomUUID(), token, body(1, "20")).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/court/not-a-uuid").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(1, "20"))).andExpect(status().isBadRequest());
        assertEquals(1, courts.findById(id).orElseThrow().getNumber());
    }

    @Test
    void duplicateNumberReturns409WithoutPartialUpdate() throws Exception {
        UUID id = court(1);
        court(2);
        update(id, token, body(2, "99").replace("Court", "Changed"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").exists());
        var saved = courts.findById(id).orElseThrow();
        assertEquals("Court", saved.getName());
        assertEquals(1, saved.getNumber());
        assertEquals(new BigDecimal("20.00"), saved.getPricePerHour());
    }

    @Test
    void databaseConstraintRollsBackAnUpdateAndMapsOnlyCourtUniquenessTo409() throws Exception {
        UUID id = court(1);
        court(2);
        // Bypass the service precheck to verify the real database fallback and transaction rollback.
        var changed = courts.findById(id).orElseThrow();
        changed.updateDetails("Must roll back", 2, changed.getSportType(), BigDecimal.ZERO);
        var failure = assertThrows(DataIntegrityViolationException.class, () -> courts.saveAndFlush(changed));
        assertEquals(409, handler.handleDataIntegrityViolation(failure).getStatusCode().value());
        var saved = courts.findById(id).orElseThrow();
        assertEquals("Court", saved.getName());
        assertEquals(1, saved.getNumber());
        assertEquals(new BigDecimal("20.00"), saved.getPricePerHour());
        var unrelated = new DataIntegrityViolationException("unrelated");
        assertSame(unrelated, assertThrows(DataIntegrityViolationException.class,
                () -> handler.handleDataIntegrityViolation(unrelated)));
    }

    @Test
    void bodyCannotTransferCourtOrChangeStatus() throws Exception {
        UUID id = court(1);
        String input = body(1, "0").replace("}", ",\"facilityId\":\"" + UUID.randomUUID()
                + "\",\"ownerId\":\"" + UUID.randomUUID() + "\",\"status\":\"INACTIVE\"}");
        update(id, token, input).andExpect(status().isOk());
        var saved = courts.findById(id).orElseThrow();
        assertEquals(facility.getId(), saved.getFacility().getId());
        assertEquals("ACTIVE", saved.getStatus().name());
    }

    @Test
    void ownerListsAndUpdatesInactiveCourtsWhileOtherUsersCannotList() throws Exception {
        UUID id = court(1);
        jdbc.update("update facilities set status = 'INACTIVE' where id = ?", facility.getId());
        jdbc.update("update courts set status = 'INACTIVE' where id = ?", id);
        String path = "/api/v1/court/owner/facility/" + facility.getId();
        mvc.perform(get(path).header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sportType").value("BADMINTON"))
                .andExpect(jsonPath("$[0].pricePerHour").value(20))
                .andExpect(jsonPath("$[0].status").value("INACTIVE"));
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        for (Role role : List.of(Role.OWNER, Role.CUSTOMER)) {
            mvc.perform(get(path).header("Authorization", "Bearer " + token(user(role)))).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/court/owner/facility/" + UUID.randomUUID())
                .header("Authorization", "Bearer " + token)).andExpect(status().isNotFound());
        update(id, token, body(1, "0")).andExpect(status().isOk());
        assertEquals("INACTIVE", courts.findById(id).orElseThrow().getStatus().name());
    }

    @Test
    void serviceRejectsCustomerEvenWhenPassedOwnerId() throws Exception {
        UUID id = court(1);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken("customer", "unused",
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
        SecurityContextHolder.setContext(context);
        try {
            assertThrows(AccessDeniedException.class, () -> service.updateCourt(
                    new CourtRequest("Court", 1, SportType.BADMINTON, BigDecimal.ZERO), owner.getId(), id));
        } finally { SecurityContextHolder.clearContext(); }
    }

    @Test
    void concurrentUpdatesAndCreateCompeteForOneNumber() throws Exception {
        UUID first = court(1);
        UUID second = court(2);
        var ready = new CountDownLatch(3);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(3)) {
            List<Future<Integer>> results = new ArrayList<>();
            for (UUID id : List.of(first, second, UUID.randomUUID())) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
                    if (id.equals(first) || id.equals(second)) {
                        return update(id, token, body(3, "30")).andReturn().getResponse().getStatus();
                    }
                    return mvc.perform(post("/api/v1/court/facility/{id}", facility.getId())
                            .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                            .content(body(3, "30"))).andReturn().getResponse().getStatus();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (var result : results) statuses.add(result.get(20, TimeUnit.SECONDS));
            assertEquals(1, statuses.stream().filter(code -> code == 200 || code == 201).count());
            assertEquals(2, statuses.stream().filter(code -> code == 409).count());
        }
        assertEquals(1, jdbc.queryForObject("select count(*) from courts where facility_id = ? and number = 3", Integer.class, facility.getId()));
    }
}
