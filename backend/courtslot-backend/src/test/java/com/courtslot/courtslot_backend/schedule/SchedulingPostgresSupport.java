package com.courtslot.courtslot_backend.schedule;

import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.token.service.TokenService;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.model.Role;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.open-in-view=false", "app.bootstrap.admin.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(SchedulingPostgresSupport.FixedTime.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public abstract class SchedulingPostgresSupport {
    protected static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");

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

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected MockMvc mvc;
    @Autowired protected FacilityRepository facilities;
    @Autowired protected AppUserRepository users;
    @Autowired protected TokenService tokens;
    @Autowired protected PlatformTransactionManager transactionManager;
    protected Facility facility;
    protected AppUser owner;
    protected AppUser customer;
    protected UUID courtId;
    protected String token;

    @BeforeEach
    void setUp() {
        owner = user(Role.OWNER);
        customer = user(Role.CUSTOMER);
        token = tokens.generateAccessToken(new CustomUserDetails(owner));
        facility = facilities.saveAndFlush(Facility.builder().name(UUID.randomUUID().toString())
                .address("Test address").area("Sydney").timezone("Australia/Sydney").owner(owner).build());
        courtId = court(facility.getId(), 1);
    }

    protected AppUser user(Role role) {
        return users.saveAndFlush(AppUser.builder().email(UUID.randomUUID() + "@example.com")
                .passwordHash("unused").role(role).build());
    }

    protected UUID court(UUID facilityId, int number) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into courts (id, facility_id, name, number, sport_type, price_per_hour) values (?, ?, ?, ?, 'BADMINTON', 20)",
                id, facilityId, "Court " + number, number);
        return id;
    }

    protected UUID booking(UUID court, String status, long startsInSeconds, long endsInSeconds) {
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

    protected void blackout(UUID court, long start, long end) {
        jdbc.update("insert into court_blackouts (court_id, starts_at, ends_at, reason) values (?, ?, ?, 'Maintenance')",
                court, Timestamp.from(NOW.plusSeconds(start)), Timestamp.from(NOW.plusSeconds(end)));
    }

    protected <T> T whileFacilityLocked(Callable<T> request, Runnable beforeCommit) throws Exception {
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
