package com.courtslot.courtslot_backend.booking.controller;

import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;
import com.courtslot.courtslot_backend.booking.dto.response.BookingDetailsResponse;
import com.courtslot.courtslot_backend.booking.dto.response.BookingResponse;
import com.courtslot.courtslot_backend.booking.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/booking")
@RequiredArgsConstructor
public class BookingController {
    private final BookingService bookingService;

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(
            @RequestBody @Valid BookingRequest request,
            @RequestHeader("Idempotency-Key") String key,
            @AuthenticationPrincipal Jwt jwt) {

        BookingResponse response = bookingService.createBooking(
                request,
                customerId(jwt),
                key
        );

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequestUri()
                .path("/{id}")
                .buildAndExpand(response.bookingId())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @PatchMapping("/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelBooking(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        bookingService.cancelBooking(customerId(jwt), id);
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingDetailsResponse> getBookingDetails(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(bookingService.getBookingDetails(customerId(jwt), id));
    }

    @GetMapping()
    public PagedModel<BookingResponse> getHistoryBooking(@PageableDefault(size = 20, page = 0, sort = {"createdAt"} , direction = Sort.Direction.DESC)
                                          Pageable pageable, @AuthenticationPrincipal Jwt jwt){
        UUID ownerId = customerId(jwt);
        return new PagedModel<>(bookingService.getHistoryBooking(pageable,ownerId));
    }

    private static UUID customerId(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getClaimAsString("user_id"));
        } catch (IllegalArgumentException | NullPointerException invalidClaim) {
            throw new BadCredentialsException("Invalid customer identity");
        }
    }
}
