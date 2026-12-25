package com.courtslot.courtslot_backend.booking.dto.request;

import com.courtslot.courtslot_backend.booking.validation.ValidTimeRange;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

@ValidTimeRange
public record BookingItemRequest(
        @NotNull(message = "Please choose court to book")
        UUID courtId,
        @Future
        @NotNull(message = "Please choose booking duration")
        Instant startsAt,
        @Future
        @NotNull(message = "Please choose booking duration")
        Instant endsAt
) {
}
