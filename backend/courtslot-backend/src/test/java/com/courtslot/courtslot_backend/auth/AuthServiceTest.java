package com.courtslot.courtslot_backend.auth;

import com.courtslot.courtslot_backend.auth.dto.LoginResponse;
import com.courtslot.courtslot_backend.auth.dto.UserRequest;
import com.courtslot.courtslot_backend.auth.service.AuthServiceImp;
import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.token.dto.RefreshTokenInfo;
import com.courtslot.courtslot_backend.token.model.RefreshToken;
import com.courtslot.courtslot_backend.token.repository.RefreshTokenRepository;
import com.courtslot.courtslot_backend.token.service.TokenService;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTest{

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TokenService tokenService;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private HttpServletResponse response;

    @InjectMocks
    private AuthServiceImp authService;

    @Test
    void signIn_shouldReturnAccessTokenAndSavedAccessToken(){
        UserRequest userRequest = new UserRequest("duong@gmail", "1234");
        //create Mock
        Authentication authentication = mock(Authentication.class);

        CustomUserDetails customUserDetails = mock(CustomUserDetails.class);

        Instant expiredAt = Instant.now().plus(Duration.ofDays(7));

        AppUser appUser = mock(AppUser.class);

        UUID userId = UUID.randomUUID();

        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(customUserDetails);

        when(customUserDetails.getId()).thenReturn(userId);

        when(appUserRepository.getReferenceById(userId))
                .thenReturn(appUser);

        when(tokenService.generateAccessToken(customUserDetails))
                .thenReturn("access-123");

        when(tokenService.generateRefreshToken(customUserDetails)).thenReturn(
                new RefreshTokenInfo(
                        "refresh-123",
                        expiredAt,
                        60400000
                )
        );


        //Act

        LoginResponse result = authService.signIn(userRequest,response);

        assertEquals("access-123", result.token());

        ArgumentCaptor<RefreshToken> captor =
                ArgumentCaptor.forClass(RefreshToken.class);

        verify(refreshTokenRepository).save(captor.capture());

        RefreshToken savedToken = captor.getValue();

        assertNotEquals("refresh-token-123", savedToken.getTokenHash());
        assertEquals(expiredAt, savedToken.getExpiresAt());
        assertEquals(appUser, savedToken.getAppUser());

    }

    @Test
    void signIn_fail(){
        UserRequest userRequest = new UserRequest("duong@gmail", "1234");

        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Invalid credentials"));

        assertThrows(BadCredentialsException.class,() -> authService.signIn(userRequest,response));


        verifyNoInteractions(
                tokenService,
                refreshTokenRepository,
                appUserRepository,
                response
        );
    }

}
