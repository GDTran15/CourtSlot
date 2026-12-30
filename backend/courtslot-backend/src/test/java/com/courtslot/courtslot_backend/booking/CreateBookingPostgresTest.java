package com.courtslot.courtslot_backend.booking;

import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.schedule.SchedulingPostgresSupport;
import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.user.model.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class CreateBookingPostgresTest extends SchedulingPostgresSupport {
    private String access;
    private final ObjectMapper json = new ObjectMapper();

    private void assertProblem(MockHttpServletResponse response, int status, String detail) throws Exception {
        assertEquals(status, response.getStatus());
        assertNotNull(response.getContentType());
        assertTrue(response.getContentType().startsWith("application/problem+json"));
        var body = json.readTree(response.getContentAsString());
        assertEquals(status, body.get("status").asInt());
        assertEquals(detail, body.get("detail").asString());
    }

    @BeforeEach
    void openFacility() {
        access = tokens.generateAccessToken(new CustomUserDetails(customer));
        jdbc.update("insert into facility_hours (facility_id, day_of_week, opens_at, closes_at) "
                + "values (?, 4, '00:00', '23:00')", facility.getId());
    }

    private String item(UUID id, int start, int end) {
        return """
                {"courtId":"%s","startsAt":"%s","endsAt":"%s"}
                """.formatted(id, NOW.plusSeconds(start * 3600L), NOW.plusSeconds(end * 3600L));
    }

    private MockHttpServletResponse submit(String jwt, String key, String... items) throws Exception {
        var request = post("/api/v1/booking").contentType("application/json")
                .content("{\"bookingItemRequestList\":[" + String.join(",", items) + "]}");
        if (jwt != null) request.header("Authorization", "Bearer " + jwt);
        if (key != null) request.header("Idempotency-Key", key);
        return mvc.perform(request).andReturn().getResponse();
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table + " where "
                + (table.equals("bookings") ? "customer_id" : "user_id") + " = ?", Integer.class, customer.getId());
    }

    @Test
    void authenticatesCustomerAndValidatesRequestBeforeWriting() throws Exception {
        String valid = item(courtId, 2, 3);
        var anonymous = submit(null, "a", valid);
        assertProblem(anonymous, 401, "Customer authentication required");
        assertNotNull(anonymous.getHeader("WWW-Authenticate"));
        assertProblem(submit("invalid", "a", valid), 401, "Customer authentication required");
        assertProblem(submit(token, "a", valid), 403, "Customer account required");
        assertProblem(submit(access, null, valid), 400, "The Idempotency-Key header is required.");
        assertProblem(submit(access, " ", valid), 400, "Idempotency-Key must not be blank.");
        assertProblem(submit(access, "k".repeat(256), valid), 400, "Idempotency-Key must be 255 characters or fewer.");
        assertProblem(submit(access, "a", "{"), 400, "Missing or malformed request body");
        assertEquals(400, submit(access, "a").getStatus());
        assertEquals(400, submit(access, "a", "null").getStatus());
        assertEquals(400, submit(access, "a", item(courtId, 0, 1)).getStatus());
        assertEquals(0, count("bookings"));
        assertEquals(0, count("idempotency_requests"));
    }

    @Test
    void invalidStoredTimezoneReturnsSafeProblemAndRollsBack() throws Exception {
        jdbc.update("update facilities set timezone = 'Invalid/InternalZone' where id = ?", facility.getId());
        var response = submit(access, "internal", item(courtId, 2, 3));
        assertProblem(response, 500, "Unable to create booking");
        assertFalse(response.getContentAsString().contains("InternalZone"));
        assertEquals(0, count("bookings"));
        assertEquals(0, count("idempotency_requests"));
    }

    @Test
    void priceOverflowReturnsProblemAndRollsBackClaim() throws Exception {
        jdbc.update("update courts set price_per_hour = 9999999999.99 where id = ?", courtId);
        assertProblem(submit(access, "price", item(courtId, 2, 4)), 400, "The booking total exceeds the maximum of 9,999,999,999.99.");
        assertEquals(0, count("bookings"));
        assertEquals(0, count("idempotency_requests"));
    }

    @Test
    void processingKeyTellsCustomerToRetryWithSameKey() throws Exception {
        String body = item(courtId, 2, 3);
        assertEquals(201, submit(access, "pending", body).getStatus());
        jdbc.update("update idempotency_requests set status = 'PROCESSING', booking_id = null where user_id = ?",
                customer.getId());
        assertProblem(submit(access, "pending", body), 409,
                "This booking is still being processed. Retry with the same Idempotency-Key.");
        assertEquals(1, count("bookings"));
    }

    @Test
    void pricesEachIntervalAndReplaysOriginalSnapshot() throws Exception {
        UUID other = court(facility.getId(), 2);
        jdbc.update("update courts set price_per_hour = 12.75 where id = ?", other);
        String first = item(courtId, 14, 16);
        String second = item(courtId, 18, 20);
        String third = item(other, 14, 17);
        var response = submit(access, "multi", first, second, third);
        assertEquals(201, response.getStatus());
        UUID id = jdbc.queryForObject("select id from bookings where customer_id = ? and status = 'CONFIRMED' "
                + "and total_price = 118.25", UUID.class, customer.getId());
        assertTrue(response.getContentAsString().contains(id.toString()));
        assertTrue(response.getContentAsString().contains("118.25"));
        assertEquals(List.of(new BigDecimal("38.25"), new BigDecimal("40.00"), new BigDecimal("40.00")),
                jdbc.queryForList("select item_price from booking_items where booking_id = ? and is_active "
                        + "order by item_price", BigDecimal.class, id));
        jdbc.update("update courts set price_per_hour = 99 where id = ?", courtId);
        var retry = submit(access, "multi", third, second, first);
        assertEquals(201, retry.getStatus());
        assertEquals(response.getContentAsString(), retry.getContentAsString());
        assertProblem(submit(access, "multi", item(courtId, 16, 18)), 409,
                "This Idempotency-Key was used for different booking details. Use a new key for a new booking.");
        assertEquals(1, count("bookings"));
        assertEquals(1, count("idempotency_requests"));
        String another = tokens.generateAccessToken(new CustomUserDetails(user(Role.CUSTOMER)));
        assertEquals(201, submit(another, "multi", item(courtId, 16, 18)).getStatus());
    }

    @Test
    void rollsBackClaimAndAllItemsOnBlackoutThenAllowsRetry() throws Exception {
        String a = item(courtId, 2, 3);
        String b = item(courtId, 5, 6);
        blackout(courtId, 5 * 3600, 6 * 3600);
        assertProblem(submit(access, "retry", a, b), 409,
                "Court " + courtId + " is unavailable from " + NOW.plusSeconds(5 * 3600)
                        + " to " + NOW.plusSeconds(6 * 3600) + ".");
        assertEquals(0, count("bookings"));
        assertEquals(0, count("idempotency_requests"));
        jdbc.update("update court_blackouts set deleted_at = now() where court_id = ?", courtId);
        assertEquals(201, submit(access, "retry", a, b).getStatus());
    }

    @Test
    void waitsForBlackoutWriterThenRechecks() throws Exception {
        var response = whileFacilityLocked(() -> submit(access, "blocked", item(courtId, 2, 4)),
                () -> blackout(courtId, 3 * 3600, 4 * 3600));
        assertEquals(409, response.getStatus());
        assertEquals(0, count("idempotency_requests"));
    }

    @Test
    void rejectsMixedFacilitiesAndInactiveCourts() throws Exception {
        var otherFacility = facilities.saveAndFlush(Facility.builder().name(UUID.randomUUID().toString())
                .address("Second site").area("Sydney").timezone("Australia/Sydney").owner(owner).build());
        UUID other = court(otherFacility.getId(), 1);
        assertEquals(404, submit(access, "mixed", item(courtId, 2, 3), item(other, 3, 4)).getStatus());
        jdbc.update("update courts set status = 'INACTIVE' where id = ?", courtId);
        assertEquals(404, submit(access, "inactive", item(courtId, 2, 3)).getStatus());
        assertEquals(0, count("bookings"));
        assertEquals(0, count("idempotency_requests"));
    }

    @Test
    void rollbackAfterFlushRemovesBookingItemsAndClaim() throws Exception {
        String body = item(courtId, 3, 5);
        new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
            var response = assertDoesNotThrow(() -> submit(access, "rollback", body));
            assertEquals(201, response.getStatus());
            assertEquals(1, count("bookings"));
            assertEquals(1, count("idempotency_requests"));
            assertEquals(1, jdbc.queryForObject("select count(*) from booking_items where court_id = ?",
                    Integer.class, courtId));
            tx.setRollbackOnly();
        });
        assertEquals(0, count("bookings"));
        assertEquals(0, count("idempotency_requests"));
        assertEquals(0, jdbc.queryForObject("select count(*) from booking_items where court_id = ?",
                Integer.class, courtId));
        assertEquals(201, submit(access, "rollback", body).getStatus());
    }

    @Test
    void concurrentIdenticalRetriesReturnOneBooking() throws Exception {
        var responses = race("same", "same");
        assertEquals(201, responses.getFirst().getStatus());
        assertEquals(201, responses.getLast().getStatus());
        assertEquals(responses.getFirst().getContentAsString(), responses.getLast().getContentAsString());
    }

    @Test
    void concurrentDifferentKeysCannotDoubleBook() throws Exception {
        var responses = race("one", "two");
        assertEquals(List.of(201, 409), responses.stream().map(MockHttpServletResponse::getStatus).sorted().toList());
    }

    private List<MockHttpServletResponse> race(String a, String b) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futures = List.of(a, b).stream().map(key -> pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return submit(access, key, item(courtId, 3, 5));
            })).toList();
            var results = List.of(futures.getFirst().get(15, TimeUnit.SECONDS),
                    futures.getLast().get(15, TimeUnit.SECONDS));
            assertEquals(1, count("bookings"));
            assertEquals(1, count("idempotency_requests"));
            return results;
        }
    }
}
