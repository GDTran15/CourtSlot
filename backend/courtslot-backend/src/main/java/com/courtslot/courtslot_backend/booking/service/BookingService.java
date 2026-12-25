package com.courtslot.courtslot_backend.booking.service;

import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;

public interface BookingService {
    void createBooking(BookingRequest request);
}
