package com.courtslot.courtslot_backend.booking.dto.response;

import com.courtslot.courtslot_backend.booking.model.Booking;

import java.math.BigDecimal;
import java.util.UUID;

public record BookingResponse(UUID bookingId, BigDecimal totalPrice) {
    public static BookingResponse from(Booking booking) {
        return new BookingResponse(booking.getId(), booking.getTotalPrice());
    }
}
