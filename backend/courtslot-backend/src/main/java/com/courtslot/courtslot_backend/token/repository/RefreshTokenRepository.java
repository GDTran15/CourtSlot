package com.courtslot.courtslot_backend.token.repository;

import com.courtslot.courtslot_backend.token.model.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {
}
