package com.courtslot.courtslot_backend.user.service;

import com.courtslot.courtslot_backend.auth.dto.UserResponse;

import java.util.UUID;

public interface UserService {

    public UserResponse getUserDetails(UUID userId);
}
