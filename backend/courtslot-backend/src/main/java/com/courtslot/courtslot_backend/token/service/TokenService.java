package com.courtslot.courtslot_backend.token.service;

import com.courtslot.courtslot_backend.security.CustomUserDetails;
import com.courtslot.courtslot_backend.token.dto.RefreshTokenInfo;
import com.courtslot.courtslot_backend.token.model.RefreshToken;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TokenService {

    @Value("${app.jwt.access.key}")
    private String accessKey;

    @Value("${app.jwt.refresh.key}")
    private String refreshKey;

    @Value("${app.jwt.access.exp}")
    private long accessExp;

    @Value("${app.jwt.refresh.exp}")
    private long refreshExp;


    public String generateAccessToken(CustomUserDetails customUserDetails) {

        Map<String, Object> claims = new HashMap<>();

        Set<String> roles = customUserDetails.getAuthorities()
                                       .stream()
                                       .map(GrantedAuthority::getAuthority)
                                       .collect(Collectors.toSet());

        claims.put("roles", roles);
        claims.put("token_type", "access");
        claims.put("user_id", customUserDetails.getId());

        return buildToken(
                claims,
                customUserDetails,
                accessExp,
                accessKey
        );
    }


    public RefreshTokenInfo generateRefreshToken(CustomUserDetails userDetails) {

        Map<String, Object> claims = new HashMap<>();

        claims.put("token_type", "refresh");
        claims.put("user_id", userDetails.getId());

        String token = buildToken(
                claims,
                userDetails,
                refreshExp,
                refreshKey
        );
        return new RefreshTokenInfo(token, Instant.from(Instant.now().plusMillis(refreshExp)),refreshExp);
    }


    public Claims parseRefreshToken(String token) {
        return Jwts.parser()
                   .verifyWith(getKey(refreshKey))
                   .build()
                   .parseSignedClaims(token)
                   .getPayload();
    }





    private String buildToken(
            Map<String, Object> claims,
            UserDetails userDetails,
            long expiration,
            String key
    ) {

        Instant issuedAt = Instant.now();

        return Jwts.builder()
                   .id(UUID.randomUUID().toString())
                   .subject(userDetails.getUsername())
                   .claims(claims)
                   .issuedAt(Date.from(issuedAt))
                   .expiration(
                           Date.from(
                                   issuedAt.plusMillis(expiration)
                           )
                   )
                   .signWith(getKey(key), Jwts.SIG.HS256)
                   .compact();
    }


    public SecretKey getKey(String secret) {

        byte[] keyBytes = Decoders.BASE64.decode(secret);

        return Keys.hmacShaKeyFor(keyBytes);
    }
}
