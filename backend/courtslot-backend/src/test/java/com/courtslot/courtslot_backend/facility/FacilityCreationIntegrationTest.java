package com.courtslot.courtslot_backend.facility;

import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.token.service.TokenService;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.model.Role;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:facilitycreation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.open-in-view=false",
        "app.bootstrap.admin.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FacilityCreationIntegrationTest {
    private static final String BASE_REQUEST = """
            {"name":"Test court","address":"1 Test St","area":"Sydney","timezone":"Australia/Sydney"}
            """;
    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired TokenService tokens;
    @MockitoSpyBean FacilityRepository facilities;
    private AppUser owner;
    private String accessToken;

    @BeforeEach
    void setUp() {
        owner = users.saveAndFlush(AppUser.builder().email(UUID.randomUUID() + "@example.com")
                .passwordHash("unused-test-password-hash").role(Role.OWNER).build());
        accessToken = tokens.generateAccessToken(new CustomUserDetails(owner));
    }

    static Stream<Arguments> invalidFields() {
        return Stream.of("name", "address", "area", "timezone").flatMap(field -> Stream.of(
                Arguments.of(field, null),
                Arguments.of(field, ""),
                Arguments.of(field, "   "),
                Arguments.of(field, "a".repeat(field.equals("name") || field.equals("address") ? 256 : 65))
        ));
    }

    @ParameterizedTest
    @MethodSource("invalidFields")
    void rejectsMissingBlankAndOversizedFields(String field, String value) throws Exception {
        long before = facilities.count();
        mvc.perform(post("/api/v1/facility").header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JsonPath.parse(BASE_REQUEST).set("$." + field, value).jsonString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error." + field).exists());
        assertEquals(before, facilities.count());
    }

    @Test
    void rejectsUnknownTimezone() throws Exception {
        mvc.perform(post("/api/v1/facility").header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JsonPath.parse(BASE_REQUEST).set("$.timezone", "banana").jsonString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.timezone").exists());
    }

    @Test
    void createsFacilityWithOwnerAndReturns409ForDuplicate() throws Exception {
        String name = UUID.randomUUID().toString();
        String body = JsonPath.parse(BASE_REQUEST).set("$.name", name).jsonString();
        MvcResult result = create(body);
        assertEquals(201, result.getResponse().getStatus());
        String location = result.getResponse().getHeader("Location");
        assertNotNull(location);
        UUID id = UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
        var saved = facilities.findById(id).orElseThrow();
        assertEquals(owner.getId(), saved.getOwner().getId());
        assertEquals("Australia/Sydney", saved.getTimezone());
        assertEquals(FacilityStatus.ACTIVE, saved.getStatus());
        assertEquals(409, create(body).getResponse().getStatus());
    }

    @Test
    void acceptsMaximumFieldLengthsAndUtcTimezone() throws Exception {
        String body = JsonPath.parse(BASE_REQUEST)
                .set("$.name", "n".repeat(255))
                .set("$.address", "a".repeat(255))
                .set("$.area", "s".repeat(64))
                .set("$.timezone", "UTC").jsonString();
        assertEquals(201, create(body).getResponse().getStatus());
    }

    @Test
    void concurrentDuplicatesAreRejectedByDatabaseEvenWhenBothPrechecksPass() throws Exception {
        String name = UUID.randomUUID().toString();
        String body = JsonPath.parse(BASE_REQUEST).set("$.name", name).jsonString();
        CyclicBarrier bothPrechecks = new CyclicBarrier(2);
        // Force the stale-read scenario while retaining real database inserts.
        doAnswer(invocation -> {
            bothPrechecks.await(10, TimeUnit.SECONDS);
            return false;
        }).when(facilities).existsByNameAndAddress(name, "1 Test St");
        long before = facilities.count();
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> request = () -> create(body).getResponse().getStatus();
            var first = executor.submit(request);
            var second = executor.submit(request);
            List<Integer> statuses = Stream.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS))
                    .sorted().toList();
            assertEquals(List.of(201, 409), statuses);
        }
        assertEquals(before + 1, facilities.count());
    }

    private MvcResult create(String body) throws Exception {
        return mvc.perform(post("/api/v1/facility").header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    }
}
