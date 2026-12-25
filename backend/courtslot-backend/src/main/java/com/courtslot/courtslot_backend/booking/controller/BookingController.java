package com.courtslot.courtslot_backend.booking.controller;

import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;
import com.courtslot.courtslot_backend.booking.service.BookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/booking")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @PostMapping()
    public ResponseEntity<Void> createBooking(@RequestBody BookingRequest request){
        bookingService.createBooking(request);
        return
    }


}
