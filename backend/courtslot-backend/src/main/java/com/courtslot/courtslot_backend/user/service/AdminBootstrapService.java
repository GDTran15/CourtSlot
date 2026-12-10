package com.courtslot.courtslot_backend.user.service;

import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.model.Role;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapService {

    private final AppUserRepository appUserRepository;

    private final PasswordEncoder passwordEncoder;

    public void initializeOwnerUser(String email, String password){
        if (appUserRepository.existsByEmail(email)){
            log.info("Admin account already exists");
            return;
        }
        if (email == null || email.isBlank()){
            throw new IllegalStateException("Owner email is required");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("Admin password is required");
        }

        email = email.strip().toLowerCase(Locale.ROOT);

        AppUser admin = AppUser.builder()
                               .email(email)
                               .passwordHash(passwordEncoder.encode(password))
                               .role(Role.OWNER)
                               .build();

        appUserRepository.save(admin);

        log.info("Initial admin account created");

    }
}
