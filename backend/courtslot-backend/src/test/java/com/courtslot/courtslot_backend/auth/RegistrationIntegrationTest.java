package com.courtslot.courtslot_backend.auth;

import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class RegistrationIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AppUserRepository userRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    private static final String EMAIL = "player@example.com";
    private static final String PASSWORD  = "court-secret";

    private static final String REQUEST = """
            {
              "email": "player@example.com",
              "password": "court-secret"
            }
            """;

    @Test
    void registerSuccess() throws Exception{
        long before = userRepository.count();

        mockMvc.perform(post("/api/v1/auth/sign-up")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST))
                .andExpect(status().isNoContent())
                .andExpect(MockMvcResultMatchers.content().string(""));

        userRepository.flush();
        var saved = userRepository.findByEmail(EMAIL).orElseThrow();

        assertEquals(before +1, userRepository.count());
        assertNotEquals(PASSWORD, saved.getPasswordHash());
        assertTrue(
                passwordEncoder.matches(PASSWORD, saved.getPasswordHash())
        );
    }

    @Test
    void duplicateEmailReturnsConflict() throws Exception{

        mockMvc.perform(post("/api/v1/auth/sign-up")
                       .with(csrf())
                       .contentType(MediaType.APPLICATION_JSON)
                       .content(REQUEST))
               .andExpect(status().isNoContent());

        userRepository.flush();

        long before = userRepository.count();
        var original = userRepository.findByEmail(EMAIL).orElseThrow();

        var originalId = original.getId();
        var originalHash = original.getPasswordHash();

        mockMvc.perform(post("/api/v1/auth/sign-up")
                       .with(csrf())
                       .contentType(MediaType.APPLICATION_JSON)
                       .content(REQUEST.replace(PASSWORD, "another-secret")))
               .andExpect(status().isConflict())
               .andExpect(jsonPath("$.title")
                       .value("Resource already existed"))
               .andExpect(jsonPath("$.detail")
                       .value(EMAIL + " already used"));

        userRepository.flush();

        assertEquals(before, userRepository.count());

        var saved = userRepository.findByEmail(EMAIL).orElseThrow();
        assertEquals(originalId, saved.getId());
        assertEquals(originalHash, saved.getPasswordHash());

    }
}
