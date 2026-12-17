package com.courtslot.courtslot_backend.court;

import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.court.service.CourtMapper;
import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.model.Role;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import net.bytebuddy.description.modifier.Ownership;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.springframework.security.test.web.servlet
        .request.SecurityMockMvcRequestPostProcessors.jwt;

import static org.springframework.test.web.servlet
        .result.MockMvcResultMatchers.header;
@SpringBootTest
@AutoConfigureMockMvc
public class CourtControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CourtRepository courtRepository;

    @Autowired

    private FacilityRepository facilityRepository;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private CourtMapper courtMapper;

    @Autowired
    private ObjectMapper objectMapper;

    private Facility facility;

    private AppUser owner;

    @BeforeEach
    void setup(){

            AppUser owner = new AppUser();
            owner.setEmail("owner@test.com");
            owner.setPasswordHash("test-password");
            owner.setRole(Role.OWNER);

            owner = userRepository.save(owner);


            Facility facility = new Facility();
            facility.setName("Test Facility");
            facility.setAddress("Ho Chi Minh City");
            facility.setOwner(owner);
            facility.setStatus(FacilityStatus.ACTIVE);

            facility = facilityRepository.save(facility);



    }





    @Test
    void createCourt_withoutAuthentication_shouldReturn401()
            throws Exception {

        UUID facilityId = UUID.randomUUID();

        mockMvc.perform(
                       post("/api/v1/facilities/{facilityId}/courts", facilityId)
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{}")
               )
               .andExpect(status().isUnauthorized());
    }

    @Test
    void createCourt_shouldReturn201() throws Exception {

        String request = """
        {
            "name": "Court 1",
            "number": 1,
            "sportType": "BADMINTON",
            "pricePerHour": 150000
        }
        """;

        mockMvc.perform(
                       post("/api/v1/facilities/{facilityId}/courts", facility.getId())
                               .with(jwt()
                                       .jwt(token -> token.claim(
                                               "user_id", owner.getId().toString()))
                                       .authorities(
                                               new SimpleGrantedAuthority("ROLE_OWNER")))
                               .contentType(MediaType.APPLICATION_JSON)
                               .content(request)
               )
               .andExpect(status().isCreated())
               .andExpect(header().exists("Location"));
    }
}
