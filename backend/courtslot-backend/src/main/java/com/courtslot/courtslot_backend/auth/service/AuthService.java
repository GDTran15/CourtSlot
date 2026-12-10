package com.courtslot.courtslot_backend.auth.service;

import com.courtslot.courtslot_backend.auth.dto.LoginResponse;
import com.courtslot.courtslot_backend.auth.dto.UserRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

public interface AuthService {

    void signUp(UserRequest userRequest);


    LoginResponse signIn(UserRequest request, HttpServletResponse response);

    LoginResponse refresh(String refreshToken, HttpServletResponse response);

    void logout(String refreshToken, HttpServletResponse response);
}
