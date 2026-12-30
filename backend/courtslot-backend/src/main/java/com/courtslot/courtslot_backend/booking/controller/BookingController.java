package com.courtslot.courtslot_backend.booking.controller;

import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;
import com.courtslot.courtslot_backend.booking.dto.response.BookingResponse;
import com.courtslot.courtslot_backend.booking.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/booking")
@RequiredArgsConstructor
public class BookingController {
    private final BookingService bookingService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse createBooking(@RequestBody @Valid BookingRequest request,
                                         @RequestHeader("Idempotency-Key") String key,
                                         @AuthenticationPrincipal Jwt jwt) {
        UUID customerId;
        try {
            customerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        } catch (IllegalArgumentException | NullPointerException invalidClaim) {
            throw new BadCredentialsException("Invalid customer identity");
        }
        return bookingService.createBooking(request, customerId, key);
    }
}
