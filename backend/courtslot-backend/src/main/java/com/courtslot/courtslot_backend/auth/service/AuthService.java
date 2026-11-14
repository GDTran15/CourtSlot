package com.courtslot.courtslot_backend.auth.service;

import com.courtslot.courtslot_backend.auth.dto.UserRequest;

public interface AuthService {

    void signUp(UserRequest userRequest);
}
