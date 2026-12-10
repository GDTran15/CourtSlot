package com.courtslot.courtslot_backend.auth.controller;


import com.courtslot.courtslot_backend.auth.dto.LoginResponse;
import com.courtslot.courtslot_backend.auth.dto.UserRequest;
import com.courtslot.courtslot_backend.auth.dto.UserResponse;
import com.courtslot.courtslot_backend.auth.service.AuthService;
import com.courtslot.courtslot_backend.token.model.RefreshToken;
import com.courtslot.courtslot_backend.token.service.TokenService;
import com.courtslot.courtslot_backend.user.service.UserService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    private final UserService userService;

    @PostMapping("/sign-up")
    public ResponseEntity<Void> signUp(@RequestBody @Valid UserRequest request){
        authService.signUp(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sign-in")
    public ResponseEntity<LoginResponse> signIn(@RequestBody @Valid UserRequest request, HttpServletResponse httpServletResponse){
        return ResponseEntity.ok(authService.signIn(request,httpServletResponse));
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getUser(@AuthenticationPrincipal Jwt jwt){
        UUID userId = UUID.fromString(jwt.getClaimAsString("user_id"));
        return ResponseEntity.ok(userService.getUserDetails(userId));
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(@CookieValue(name = "refresh-token", required = false)
                                                 String refreshToken, HttpServletResponse response){
        if (refreshToken == null || refreshToken.isBlank()){
            throw new BadCredentialsException("Invalid refresh token");
        }
        return ResponseEntity.ok(authService.refresh(refreshToken,response));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = "refresh-token", required = false) String refreshToken,
            HttpServletResponse response) {
        authService.logout(refreshToken, response);
        return ResponseEntity.noContent().build();
    }

}
