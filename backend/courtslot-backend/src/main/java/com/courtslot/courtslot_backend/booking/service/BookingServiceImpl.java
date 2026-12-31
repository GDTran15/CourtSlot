package com.courtslot.courtslot_backend.booking.service;

import com.courtslot.courtslot_backend.booking.dto.request.BookingItemRequest;
import com.courtslot.courtslot_backend.booking.dto.request.BookingRequest;
import com.courtslot.courtslot_backend.booking.dto.response.BookingDetailsResponse;
import com.courtslot.courtslot_backend.booking.dto.response.BookingResponse;
import com.courtslot.courtslot_backend.booking.model.*;
import com.courtslot.courtslot_backend.booking.repo.BookingRepository;
import com.courtslot.courtslot_backend.booking.repo.IdempotencyRequestRepository;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.exception.BookingConflictException;
import com.courtslot.courtslot_backend.exception.BookingCreationException;
import com.courtslot.courtslot_backend.exception.BookingPriceLimitException;
import com.courtslot.courtslot_backend.exception.IdempotencyConflictException;
import com.courtslot.courtslot_backend.exception.InvalidIdempotencyKeyException;
import com.courtslot.courtslot_backend.exception.ResourceNotFoundException;
import com.courtslot.courtslot_backend.facility.repo.FacilityRepository;
import com.courtslot.courtslot_backend.user.model.AppUser;
import com.courtslot.courtslot_backend.user.model.Role;
import com.courtslot.courtslot_backend.user.repository.AppUserRepository;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BookingServiceImpl implements BookingService {
    private final AppUserRepository userRepository;
    private final IdempotencyRequestRepository requestRepository;
    private final BookingValidator validator;
    private final BookingRepository bookingRepository;
    private final FacilityRepository facilityRepository;
    private final CourtRepository courtRepository;
    private final Clock clock;

    @Override
    @Transactional
    @PreAuthorize("hasRole('CUSTOMER') and authentication.principal.claims['user_id'] == #customerId.toString()")
    public BookingResponse createBooking(BookingRequest request, UUID customerId, String key) {
        if (key == null || key.isBlank()) {
            throw new InvalidIdempotencyKeyException("Idempotency-Key must not be blank.");
        }
        if (key.length() > 255) {
            throw new InvalidIdempotencyKeyException("Idempotency-Key must be 255 characters or fewer.");
        }
        AppUser customer = userRepository.findById(customerId)
                .filter(user -> user.getRole() == Role.CUSTOMER)
                .orElseThrow(() -> new AccessDeniedException("Customer account required"));
        //hash request
        String hash = fingerprint(request.bookingItemRequestList());
        // PostgreSQL waits for a competing transaction on the same customer/key to finish.
        boolean claimed = requestRepository.claim(customerId, key, hash) == 1;
        IdempotencyRequest attempt = requestRepository.findByUser_IdAndRequestKey(customerId, key)
                .orElseThrow(() -> new BookingCreationException("Idempotency record missing after claim"));
        if (!claimed) {
            if (!hash.equals(attempt.getRequestHash())) {
                throw new IdempotencyConflictException(
                        "This Idempotency-Key was used for different booking details. Use a new key for a new booking.");
            }
            if (attempt.getStatus() != IdempotencyStatus.COMPLETED) {
                throw new IdempotencyConflictException(
                        "This booking is still being processed. Retry with the same Idempotency-Key.");
            }
            return BookingResponse.from(attempt.getBooking());
        }

        Map<UUID, Court> courts = validator.lockAndValidate(request);
        Booking booking = new Booking(customer, clock.instant());
        for (BookingItemRequest item : request.bookingItemRequestList()) {
            Court court = courts.get(item.courtId());
            long hours = Duration.between(item.startsAt(), item.endsAt()).toHours();
            BigDecimal price = court.getPricePerHour().multiply(BigDecimal.valueOf(hours));
            booking.addBookingItem(court, item.startsAt(), item.endsAt(), price);
        }
        if (booking.getTotalPrice().precision() > 12) {
            throw new BookingPriceLimitException("The booking total exceeds the maximum of 9,999,999,999.99.");
        }
        bookingRepository.saveAndFlush(booking);
        attempt.complete(booking);
        return BookingResponse.from(booking);
    }

    @Override
    @Transactional
    @PreAuthorize("hasRole('CUSTOMER') and authentication.principal.claims['user_id'] == #customerId.toString()")
    public void cancelBooking(UUID customerId, UUID bookingId) {
        UUID facilityId = bookingRepository.findFacilityIdByBookingIdAndCustomerId(bookingId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        facilityRepository.findByIdForUpdate(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));

        Booking booking = bookingRepository.findByIdAndCustomer_Id(bookingId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (booking.getCustomer().getRole() != Role.CUSTOMER) {
            throw new AccessDeniedException("Customer account required");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return;
        }

        List<BookingItem> items = booking.getBookingItems();
        List<UUID> courtIds = items.stream().map(item -> item.getCourt().getId()).distinct().toList();
        if (courtRepository.findAllByFacilityIdAndCourtIds(courtIds, facilityId).size() != courtIds.size()) {
            throw new ResourceNotFoundException("Court not found at facility");
        }
        Instant now = clock.instant();
        Instant earliestAllowed = now.plus(Duration.ofHours(1));
        if (items.stream().anyMatch(item -> item.getStartsAt().isBefore(earliestAllowed))) {
            throw new BookingConflictException("Cancel at least one hour before the first court start.");
        }
        booking.cancel(now);
    }

    @Override
    @Transactional(readOnly = true)
    public BookingDetailsResponse getBookingDetails(UUID customerId, UUID bookingId) {
        return bookingRepository.findDetailsByIdAndCustomer_Id(bookingId, customerId)
                .map(BookingDetailsResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
    }

    @Override
    public Page<BookingResponse> getHistoryBooking(Pageable pageable, UUID ownerId) {
        return bookingRepository.findAllByCustomer(userRepository.getReferenceById(ownerId),pageable)
                .map(BookingResponse::from);
    }

    private static String fingerprint(List<BookingItemRequest> items) {
        String canonical = items.stream()
                .map(item -> item.courtId() + "|" + item.startsAt() + "|" + item.endsAt())
                .sorted()
                .collect(Collectors.joining("\n"));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new BookingCreationException("Could not fingerprint booking request", ex);
        }
    }
}
