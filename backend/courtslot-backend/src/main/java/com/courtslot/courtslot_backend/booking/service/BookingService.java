package com.courtslot.courtslot_backend.booking.service;

import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;
import com.courtslot.courtslot_backend.booking.dto.response.BookingDetailsResponse;
import com.courtslot.courtslot_backend.booking.dto.response.BookingResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface BookingService {
    BookingResponse createBooking(BookingRequest request, UUID customerId, String key);

    void cancelBooking(UUID customerId, UUID bookingId);

    BookingDetailsResponse getBookingDetails(UUID customerId, UUID bookingId);

    Page<BookingResponse> getHistoryBooking(Pageable pageable, UUID ownerId);
}
