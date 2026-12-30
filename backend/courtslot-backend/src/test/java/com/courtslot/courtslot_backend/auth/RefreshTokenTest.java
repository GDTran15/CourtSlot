package com.courtslot.courtslot_backend.auth;

import com.courtslot.courtslot_backend.auth.controller.AuthController;
import com.courtslot.courtslot_backend.auth.service.AuthServiceImp;
import com.courtslot.courtslot_backend.exception.GlobalHandlerException;
import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.token.model.RefreshToken;
import com.courtslot.courtslot_backend.token.repository.RefreshTokenRepository;
import com.courtslot.courtslot_backend.token.service.TokenService;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.model.Role;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RefreshTokenTest {
    private static final String ACCESS_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private final RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
    private final TokenService tokens = new TokenService();
    private AuthServiceImp service;
    private MockMvc mvc;
    private AppUser user;
    private String refreshToken;
    private String tokenHash;

    @BeforeEach
    void setUp() throws Exception {
        ReflectionTestUtils.setField(tokens, "accessKey", ACCESS_KEY);
        ReflectionTestUtils.setField(tokens, "refreshKey",
                "YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=");
        ReflectionTestUtils.setField(tokens, "accessExp", 900000L);
        ReflectionTestUtils.setField(tokens, "refreshExp", 604800000L);
        service = new AuthServiceImp(null, null, null, tokens, repository);
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(service, null))
                .setControllerAdvice(new GlobalHandlerException()).build();
        user = AppUser.builder().id(UUID.randomUUID()).email("player@example.com")
                .role(Role.CUSTOMER).build();
        refreshToken = tokens.generateRefreshToken(new CustomUserDetails(user)).refreshToken();
        tokenHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(refreshToken.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void validCookieReturnsAccessTokenWithoutReplacingRefreshCookie() throws Exception {
        storedToken(Instant.now().plusSeconds(3600), null);
        mvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("refresh-token", refreshToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void sameRefreshTokenCanBeReusedAndUsesCurrentUserRole() {
        storedToken(Instant.now().plusSeconds(3600), null);
        for (Role role : List.of(Role.CUSTOMER, Role.OWNER)) {
            ReflectionTestUtils.setField(user, "role", role);
            var result = service.refresh(refreshToken, new MockHttpServletResponse());
            var claims = Jwts.parser().verifyWith(tokens.getKey(ACCESS_KEY)).build()
                    .parseSignedClaims(result.token()).getPayload();
            assertEquals(user.getId().toString(), claims.get("user_id", String.class));
            assertEquals(user.getEmail(), claims.getSubject());
            assertEquals("access", claims.get("token_type"));
            assertEquals(List.of("ROLE_" + role.name()), claims.get("roles"));
            assertTrue(claims.getExpiration().toInstant().isAfter(Instant.now()));
        }
        verify(repository, never()).save(any());
    }

    @Test
    void expiredStoredTokenReturns401() throws Exception {
        storedToken(Instant.now().minusSeconds(1), null);
        assertRejectedCookie(refreshToken);
    }

    @Test
    void revokedStoredTokenReturns401() throws Exception {
        storedToken(Instant.now().plusSeconds(3600), Instant.now());
        assertRejectedCookie(refreshToken);
    }

    @Test
    void unknownOrTamperedTokenReturns401() throws Exception {
        assertRejectedCookie(refreshToken);
        assertRejectedCookie(refreshToken + "tampered");
    }

    @Test
    void missingAndBlankCookiesReturn401() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isUnauthorized());
        assertRejectedCookie("");
        verifyNoInteractions(repository);
    }

    @Test
    void serviceRejectsMissingTokenBeforeDatabaseLookup() {
        assertThrows(BadCredentialsException.class,
                () -> service.refresh(null, new MockHttpServletResponse()));
        assertThrows(BadCredentialsException.class,
                () -> service.refresh(" ", new MockHttpServletResponse()));
        verifyNoInteractions(repository);
    }

    private void storedToken(Instant expiresAt, Instant revokedAt) {
        when(repository.findByTokenHash(tokenHash)).thenReturn(Optional.of(
                RefreshToken.builder().tokenHash(tokenHash).expiresAt(expiresAt)
                        .revokedAt(revokedAt).appUser(user).build()));
    }

    private void assertRejectedCookie(String value) throws Exception {
        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("refresh-token", value)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.token").doesNotExist());
    }
}
