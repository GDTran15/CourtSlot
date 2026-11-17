package com.courtslot.courtslot_backend.token.dto;

import java.time.Instant;

public record RefreshTokenInfo(
        String refreshToken,
        Instant expiredAt,
        long duration
) {
}
