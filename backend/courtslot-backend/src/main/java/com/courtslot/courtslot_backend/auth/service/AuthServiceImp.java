package com.courtslot.courtslot_backend.auth.service;

import com.courtslot.courtslot_backend.auth.dto.UserRequest;
import com.courtslot.courtslot_backend.exception.ResourceAlreadyExistedException;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuthServiceImp implements AuthService {

    private final AppUserRepository appUserRepository;

    private final PasswordEncoder passwordEncoder;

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
}
