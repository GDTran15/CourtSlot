package com.courtslot.courtslot_backend.booking.service;

import com.courtslot.courtslot_backend.booking.dto.request.BookingItemRequest;
import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;
import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.booking.model.BookingItem;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.model.CourtStatus;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.CourtInactiveException;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BookingServiceImpl implements BookingService{


    private final FacilityRepository facilityRepository;

    private final CourtRepository courtRepository;

    @Override
    @Transactional
    public void createBooking(BookingRequest request) {
        //validating booking
        for (BookingItemRequest bookingItemRequest: request.bookingItemRequestList()){
            if (courtRepository.existsByIdAndStatus(bookingItemRequest.courtId(), CourtStatus.ACTIVE)){
                throw new  CourtInactiveException("Court with id: " + bookingItemRequest.courtId() + " is inactive");
            }
        }

        //get facility open date

        //get


    }
}
