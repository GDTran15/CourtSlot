package com.courtslot.courtslot_backend.booking.dto.response;

import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.booking.model.BookingItem;
import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.facility.model.Facility;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record BookingDetailsResponse(
        UUID bookingId,
        Instant createdAt,
        BookingStatus status,
        Instant cancelledAt,
        BigDecimal totalPrice,
        UUID facilityId,
        String facilityName,
        String timezone,
        List<Item> items
) {
    public record Item(UUID courtId, String courtName, Integer courtNumber, Instant startsAt, Instant endsAt, BigDecimal itemPrice) {
        static Item from(BookingItem item) {
            Court court = item.getCourt();
            return new Item(court.getId(), court.getName(), court.getNumber(), item.getStartsAt(), item.getEndsAt(), item.getItemPrice());
        }
    }

    public static BookingDetailsResponse from(Booking booking) {
        List<BookingItem> bookingItems = booking.getBookingItems();
        Facility facility = bookingItems.getFirst().getCourt().getFacility();
        List<Item> items = bookingItems.stream()
                .map(Item::from)
                .sorted(Comparator.comparing(Item::startsAt).thenComparing(Item::courtId))
                .toList();
        return new BookingDetailsResponse(booking.getId(), booking.getCreatedAt(), booking.getStatus(),
                booking.getCancelledAt(), booking.getTotalPrice(), facility.getId(), facility.getName(),
                facility.getTimezone(), items);
    }
}
