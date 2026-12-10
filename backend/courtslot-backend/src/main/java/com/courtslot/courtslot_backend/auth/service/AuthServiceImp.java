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
import com.courtslot.courtslot_backend.user.model.Role;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
        String email = emailNormalizer(request.email());
        if (appUserRepository.existsByEmail(email)){
            throw new ResourceAlreadyExistedException(request.email() + " already used");
        }



    appUserRepository.save( AppUser.builder()
                                   .email(email)
                                   .passwordHash(passwordEncoder.encode(request.password()))
                                   .role(Role.CUSTOMER)
                                   .createdAt(Instant.now())
                                   .updatedAt(Instant.now())
                                   .build()
    ) ;
        
    }

    @Override
    public LoginResponse signIn(UserRequest request, HttpServletResponse response) {

        Authentication authentication = UsernamePasswordAuthenticationToken.unauthenticated(emailNormalizer(request.email()),request.password());

        authentication = authenticationManager.authenticate(authentication);

        CustomUserDetails customUserDetails = (CustomUserDetails) authentication.getPrincipal();

        String accessToken = tokenService.generateAccessToken(customUserDetails);

        RefreshTokenInfo refreshTokenInfo = tokenService.generateRefreshToken(customUserDetails);

        RefreshToken refreshToken = RefreshToken.builder()
                .tokenHash(tokenHashing(refreshTokenInfo.refreshToken()))
                                                .createdAt(Instant.now())
                                                .expiresAt(refreshTokenInfo.expiredAt())
                                                .revokedAt(null)
                                                .appUser(appUserRepository.getReferenceById(customUserDetails.getId()))
                                                .build();


        refreshTokenRepository.save(refreshToken);
        response.addCookie(generateCookie(refreshTokenInfo.refreshToken(), refreshTokenInfo.duration()));
        return new LoginResponse(accessToken);
    }

    @Override
    @Transactional(readOnly = true)
    public LoginResponse refresh(String refreshToken, HttpServletResponse response) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BadCredentialsException("Invalid refresh token");
        }

        // The exact token must match a server-issued hash; use the stored expiry and user.
        RefreshToken storedToken = refreshTokenRepository.findByTokenHash(tokenHashing(refreshToken))
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        if (storedToken.getRevokedAt() != null
                || !storedToken.getExpiresAt().isAfter(Instant.now())) {
            throw new BadCredentialsException("Invalid refresh token");
        }

        CustomUserDetails userDetails = new CustomUserDetails(storedToken.getAppUser());
        return new LoginResponse(tokenService.generateAccessToken(userDetails));
    }

    @Override
    @Transactional
    public void logout(String refreshToken, HttpServletResponse response) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokenRepository.revokeByTokenHash(tokenHashing(refreshToken), Instant.now());
        }
        response.addCookie(generateCookie("", 0));
    }

    private String emailNormalizer(String email){
        return email.trim().toLowerCase();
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
        cookie.setMaxAge(Math.toIntExact(maxAge / 1000));
        cookie.setAttribute("SameSite", "Strict");
        return cookie;
    }
}
