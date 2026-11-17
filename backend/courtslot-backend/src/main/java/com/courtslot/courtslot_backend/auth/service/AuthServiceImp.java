package com.courtslot.courtslot_backend.auth.service;

import com.courtslot.courtslot_backend.auth.dto.LoginResponse;
import com.courtslot.courtslot_backend.auth.dto.UserRequest;
import com.courtslot.courtslot_backend.exception.ResourceAlreadyExistedException;
import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.token.dto.RefreshTokenInfo;
import com.courtslot.courtslot_backend.token.model.RefreshToken;
import com.courtslot.courtslot_backend.token.repository.RefreshTokenRepository;
import com.courtslot.courtslot_backend.token.service.TokenService;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class AuthServiceImp implements AuthService {

    private final AppUserRepository appUserRepository;

    private final AuthenticationManager authenticationManager;

    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final RefreshTokenRepository refreshTokenRepository;

    public void signUp(UserRequest request) {
        if (appUserRepository.existsByEmail(request.email())){
            throw new ResourceAlreadyExistedException(request.email() + " already used");
        }

    appUserRepository.save( AppUser.builder()
                                   .email(request.email())
                                   .passwordHash(passwordEncoder.encode(request.password()))
                                   .createdAt(Instant.now())
                                   .updatedAt(Instant.now())
                                   .build()
    ) ;
        
    }

    @Override
    public LoginResponse signIn(UserRequest request, HttpServletResponse response) {

        Authentication authentication = UsernamePasswordAuthenticationToken.unauthenticated(request.email(),request.password());

        authentication = authenticationManager.authenticate(authentication);

        CustomUserDetails customUserDetails = (CustomUserDetails) authentication.getPrincipal();

        String accessToken = tokenService.generateAccessToken(customUserDetails);

        RefreshTokenInfo refreshTokenInfo = tokenService.generateRefreshToken(customUserDetails);

        response.addCookie(generateCookie(refreshTokenInfo.refreshToken(),refreshTokenInfo.duration()));

        RefreshToken refreshToken = RefreshToken.builder()
                .tokenHash(tokenHashing(refreshTokenInfo.refreshToken()))
                                                .createdAt(Instant.now())
                                                .expiresAt(refreshTokenInfo.expiredAt())
                                                .revokedAt(null)
                                                .appUser(appUserRepository.getReferenceById(customUserDetails.getId()))
                                                .build();


        refreshTokenRepository.save(refreshToken);
        return new LoginResponse(accessToken);
    }



    private String tokenHashing(String token){
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] tokenByte =  digest.digest(token.getBytes());

            return HexFormat.of().formatHex(tokenByte);

        } catch (NoSuchAlgorithmException e){
            throw new RuntimeException(e);
        }
    }

    private Cookie generateCookie(String refreshToken, long maxAge){
        Cookie cookie = new Cookie("refresh-token",refreshToken);
        cookie.setHttpOnly(true);
        cookie.setSecure(true);
        cookie.setPath("/api/v1/auth");
        cookie.setMaxAge((int) maxAge);
        cookie.setAttribute("SameSite", "Strict");
        return cookie;
    }
}
