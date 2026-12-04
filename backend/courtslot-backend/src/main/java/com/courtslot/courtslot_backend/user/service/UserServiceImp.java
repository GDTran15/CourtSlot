package com.courtslot.courtslot_backend.user.service;

import com.courtslot.courtslot_backend.auth.dto.UserResponse;
import com.courtslot.courtslot_backend.exception.ResourceNotFoundException;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.apache.catalina.User;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImp implements UserService {

    private final AppUserRepository appUserRepository;

    @Override
    public UserResponse getUserDetails(UUID userId) {
        AppUser user = appUserRepository.findById(userId)
                                        .orElseThrow(() -> new ResourceNotFoundException("User not existed"));

        return  new UserResponse(user.getEmail(),user.getCreatedAt());
    }
}
