package com.courtslot.courtslot_backend.court;

import com.courtslot.courtslot_backend.schedule.SchedulingPostgresSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CourtControllerIntegrationTest extends SchedulingPostgresSupport {

    @Test
    void createCourt_withoutAuthentication_shouldReturn401()
            throws Exception {

        UUID facilityId = UUID.randomUUID();

        mvc.perform(
                       post("/api/v1/court/facility/{facilityId}", facilityId)
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{}")
               )
               .andExpect(status().isUnauthorized());
    }

    @Test
    void createCourt_shouldReturn201() throws Exception {

        String request = """
        {
            "name": "Court 2",
            "number": 2,
            "sportType": "BADMINTON",
            "pricePerHour": 150000
        }
        """;

        mvc.perform(
                       post("/api/v1/court/facility/{facilityId}", facility.getId())
                               .header("Authorization", "Bearer " + token)
                               .contentType(MediaType.APPLICATION_JSON)
                               .content(request)
               )
               .andExpect(status().isCreated())
               .andExpect(header().exists("Location"));
    }
}
