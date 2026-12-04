package com.courtslot.courtslot_backend.auth.dto;

import java.time.Instant;

public record UserResponse (
    String email,
    Instant createdAt
) {
}
