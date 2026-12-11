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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:facilityupdate;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.open-in-view=false", "app.bootstrap.admin.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FacilityUpdateIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired FacilityRepository facilities;
    @Autowired AppUserRepository users;
    @Autowired TokenService tokens;
    AppUser owner;
    Facility facility;
    String token;

    AppUser user(Role role) {
        return users.saveAndFlush(AppUser.builder().email(UUID.randomUUID() + "@example.com")
                .passwordHash("unused").role(role).build());
    }

    String token(AppUser user) { return tokens.generateAccessToken(new CustomUserDetails(user)); }

    @BeforeEach
    void setUp() {
        owner = user(Role.OWNER);
        token = token(owner);
        facility = facilities.saveAndFlush(Facility.builder().name(UUID.randomUUID().toString())
                .address("1 Test St").area("Sydney").timezone("Australia/Sydney").owner(owner).build());
    }

    @Test
    void ownerCanPatchOneFieldWithoutChangingOthers() throws Exception {
        mvc.perform(patch("/api/v1/facility/{id}", facility.getId())
                        .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"area\":\"Melbourne\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.area").value("Melbourne"))
                .andExpect(jsonPath("$.timezone").value("Australia/Sydney"))
                .andExpect(jsonPath("$.canEdit").value(true));
        Facility saved = facilities.findById(facility.getId()).orElseThrow();
        assertEquals(facility.getName(), saved.getName());
        assertEquals(facility.getAddress(), saved.getAddress());
        assertEquals(owner.getId(), saved.getOwner().getId());
        assertEquals(facility.getStatus(), saved.getStatus());
    }

    @Test
    void anotherOwnerAndCustomerCannotUpdate() throws Exception {
        for (Role role : new Role[]{Role.OWNER, Role.CUSTOMER}) {
            mvc.perform(patch("/api/v1/facility/{id}", facility.getId())
                            .header("Authorization", "Bearer " + token(user(role)))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"area\":\"Changed\"}"))
                    .andExpect(status().isForbidden());
        }
        assertEquals("Sydney", facilities.findById(facility.getId()).orElseThrow().getArea());
    }

    @Test
    void missingAndInvalidTokensReturn401() throws Exception {
        mvc.perform(patch("/api/v1/facility/{id}", facility.getId())
                .contentType(MediaType.APPLICATION_JSON).content("{}")) .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/facility/{id}", facility.getId()).header("Authorization", "Bearer invalid")
                .contentType(MediaType.APPLICATION_JSON).content("{}")) .andExpect(status().isUnauthorized());
    }

    @Test
    void missingFacilityReturns404() throws Exception {
        mvc.perform(patch("/api/v1/facility/{id}", UUID.randomUUID()).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}")) .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\":\" \"}", "{\"address\":\"\"}", "{\"area\":null}",
            "{\"timezone\":\"banana\"}", "{\"timezone\":\" \"}"})
    void invalidPatchDoesNotChangeFacility(String body) throws Exception {
        mvc.perform(patch("/api/v1/facility/{id}", facility.getId()).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        assertEquals(facility.getName(), facilities.findById(facility.getId()).orElseThrow().getName());
    }

    @Test
    void duplicateUpdateReturns409AndRollsBack() throws Exception {
        String otherName = UUID.randomUUID().toString();
        facilities.saveAndFlush(Facility.builder().name(otherName).address("1 Test St").area("Sydney")
                .timezone("UTC").owner(owner).build());
        mvc.perform(patch("/api/v1/facility/{id}", facility.getId()).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + otherName + "\",\"area\":\"Changed\"}"))
                .andExpect(status().isConflict());
        Facility saved = facilities.findById(facility.getId()).orElseThrow();
        assertEquals(facility.getName(), saved.getName());
        assertEquals("Sydney", saved.getArea());
    }

    @Test
    void listEditPermissionDependsOnSignedInOwner() throws Exception {
        String url = "/api/v1/facility?size=1000";
        String selector = "$.content[?(@.id == '" + facility.getId() + "')].canEdit";
        mvc.perform(get(url).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath(selector).value(org.hamcrest.Matchers.contains(true)));
        mvc.perform(get(url).header("Authorization", "Bearer " + token(user(Role.OWNER))))
                .andExpect(status().isOk()).andExpect(jsonPath(selector).value(org.hamcrest.Matchers.contains(false)));
        mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(jsonPath(selector).value(org.hamcrest.Matchers.contains(false)));
    }
}
