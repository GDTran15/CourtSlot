package com.courtslot.courtslot_backend.auth;

import com.courtslot.courtslot_backend.token.repository.RefreshTokenRepository;
import com.courtslot.courtslot_backend.token.service.TokenService;
import com.courtslot.courtslot_backend.user.model.Role;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import com.jayway.jsonpath.JsonPath;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:authentication;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.open-in-view=false",
        "app.bootstrap.admin.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthenticationLifecycleTest {
    private static final String PASSWORD = "court-secret";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired AppUserRepository users;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired TokenService tokens;

    @Test
    void loginRefreshLogoutRevokesOnlyThisSessionAndLeavesAccessTokenValid() throws Exception {
        String email = register();
        MvcResult first = login(email, PASSWORD);
        Cookie cookie = first.getResponse().getCookie("refresh-token");
        assertNotNull(cookie);
        assertEquals(604800, cookie.getMaxAge());
        assertEquals("/api/v1/auth", cookie.getPath());
        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.getSecure());
        assertEquals("Strict", cookie.getAttribute("SameSite"));
        String access = accessToken(first);
        String hash = hash(cookie.getValue());
        assertNotNull(refreshTokens.findByTokenHash(hash).orElseThrow().getId());

        Cookie otherSession = login(email, PASSWORD).getResponse().getCookie("refresh-token");
        mvc.perform(post("/api/v1/auth/refresh").cookie(cookie))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));

        assertLogout(cookie);
        Instant revokedAt = refreshTokens.findByTokenHash(hash).orElseThrow().getRevokedAt();
        assertNotNull(revokedAt);
        mvc.perform(post("/api/v1/auth/refresh").cookie(cookie))
                .andExpect(status().isUnauthorized());
        assertLogout(cookie);
        assertEquals(revokedAt, refreshTokens.findByTokenHash(hash).orElseThrow().getRevokedAt());
        mvc.perform(post("/api/v1/auth/refresh").cookie(otherSession))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());
    }

    @Test
    void logoutWithoutCookieOrWithUnknownCookieStillClearsCookie() throws Exception {
        mvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("refresh-token", 0))
                .andExpect(cookie().path("refresh-token", "/api/v1/auth"));
        assertLogout(new Cookie("refresh-token", "unknown-token"));
        assertLogout(new Cookie("refresh-token", ""));
    }

    @Test
    void expiredRefreshTokenIsRejectedAndCanStillBeLoggedOut() throws Exception {
        Cookie cookie = login(register(), PASSWORD).getResponse().getCookie("refresh-token");
        var stored = refreshTokens.findByTokenHash(hash(cookie.getValue())).orElseThrow();
        Instant now = Instant.now();
        jdbc.update("update refresh_tokens set created_at = ?, expires_at = ? where id = ?",
                now.minusSeconds(60), now.minusSeconds(1), stored.getId());
        mvc.perform(post("/api/v1/auth/refresh").cookie(cookie))
                .andExpect(status().isUnauthorized());
        assertLogout(cookie);
        assertNotNull(refreshTokens.findByTokenHash(hash(cookie.getValue())).orElseThrow().getRevokedAt());
    }

    @Test
    void unknownEmailAndWrongPasswordHaveSame401Response() throws Exception {
        String email = register();
        String wrongPassword = mvc.perform(post("/api/v1/auth/sign-in")
                        .contentType(MediaType.APPLICATION_JSON).content(credentials(email, "wrong-password")))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknownEmail = mvc.perform(post("/api/v1/auth/sign-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(UUID.randomUUID() + "@example.com", PASSWORD)))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertEquals(wrongPassword, unknownEmail);
    }

    @Test
    void missingTokenReturns401ForApiAndBrowserAcceptHeaders() throws Exception {
        for (MediaType accept : new MediaType[]{MediaType.APPLICATION_JSON, MediaType.TEXT_HTML}) {
            mvc.perform(get("/api/v1/auth/me").accept(accept))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void malformedExpiredAndWrongSignatureAccessTokensReturn401() throws Exception {
        String expired = Jwts.builder().subject("player@example.com")
                .expiration(Date.from(Instant.now().minusSeconds(120)))
                .signWith(tokens.getKey("MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="))
                .compact();
        String wrongSignature = Jwts.builder().subject("player@example.com")
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(tokens.getKey("YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk="))
                .compact();
        for (String token : new String[]{"not-a-jwt", expired, wrongSignature}) {
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void customerCannotCreateFacilityButOwnerCan() throws Exception {
        String email = register();
        String customerAccess = accessToken(login(email, PASSWORD));
        String facility = """
                {"name":"Test court","address":"1 Test St","area":"Sydney","timezone":"Australia/Sydney"}
                """;
        mvc.perform(post("/api/v1/facility").contentType(MediaType.APPLICATION_JSON).content(facility))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/facility").header("Authorization", "Bearer " + customerAccess)
                        .contentType(MediaType.APPLICATION_JSON).content(facility))
                .andExpect(status().isForbidden());
        var owner = users.findByEmail(email).orElseThrow();
        jdbc.update("update app_users set role = 'OWNER' where id = ?", owner.getId());
        String ownerAccess = accessToken(login(email, PASSWORD));
        mvc.perform(post("/api/v1/facility").header("Authorization", "Bearer " + ownerAccess)
                        .contentType(MediaType.APPLICATION_JSON).content(facility))
                .andExpect(status().isCreated());
    }

    private String register() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/v1/auth/sign-up").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD)))
                .andExpect(status().isNoContent());
        assertEquals(Role.CUSTOMER, users.findByEmail(email).orElseThrow().getRole());
        return email;
    }

    private MvcResult login(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/sign-in").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, password)))
                .andExpect(status().isOk()).andReturn();
    }

    private void assertLogout(Cookie refreshCookie) throws Exception {
        mvc.perform(post("/api/v1/auth/logout").cookie(refreshCookie))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(cookie().value("refresh-token", ""))
                .andExpect(cookie().maxAge("refresh-token", 0))
                .andExpect(cookie().path("refresh-token", "/api/v1/auth"))
                .andExpect(cookie().httpOnly("refresh-token", true))
                .andExpect(cookie().secure("refresh-token", true));
    }

    private String accessToken(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    private String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private String hash(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
    }
}
