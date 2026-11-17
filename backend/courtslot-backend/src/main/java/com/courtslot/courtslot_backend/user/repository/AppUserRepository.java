package com.courtslot.courtslot_backend.user.repository;

import com.courtslot.courtslot_backend.user.model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {
    
    boolean existsByEmail(String email);

    Optional<AppUser> findByEmail(String email);
}
