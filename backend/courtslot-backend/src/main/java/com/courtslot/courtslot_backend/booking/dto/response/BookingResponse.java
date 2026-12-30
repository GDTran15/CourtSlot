package com.courtslot.courtslot_backend.booking.dto.response;

import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.booking.model.BookingStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BookingResponse(
        UUID bookingId,
        Instant createdAt,
        BookingStatus status,
        BigDecimal totalPrice
) {

    public static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getCreatedAt(),
                booking.getStatus(),
                booking.getTotalPrice());
    }
}
