package com.courtslot.courtslot_backend.booking.dto.request;

import com.courtslot.courtslot_backend.booking.model.Booking;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record BookingRequest(
        @NotNull @Valid List<BookingItemRequest> bookingItemRequestList
) {

}
