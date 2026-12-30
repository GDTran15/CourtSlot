package com.courtslot.courtslot_backend.booking;

import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import com.courtslot.courtslot_backend.booking.repo.BookingRepository;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.repo.CourtRepository;
import com.courtslot.courtslot_backend.schedule.SchedulingPostgresSupport;
import com.courtslot.courtslot_backend.exception.GlobalHandlerException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class BookingEntityPostgresTest extends SchedulingPostgresSupport {
    @Autowired GlobalHandlerException handler;
    @Autowired BookingRepository bookings;
    @Autowired CourtRepository courts;

    private Booking reservation(Court court, Instant start) {
        Booking booking = new Booking(customer, Instant.now());
        booking.addBookingItem(court, start, start.plusSeconds(3600), court.getPricePerHour());
        return booking;
    }

    @Test
    void cancellationReleasesIntervalsAndPreservesBothSnapshots() {
        Court court = courts.findById(courtId).orElseThrow();
        Instant start = Instant.now().plusSeconds(86400);
        Booking booking = reservation(court, start);
        booking.addBookingItem(court, start.plusSeconds(3600), start.plusSeconds(7200), court.getPricePerHour());
        bookings.saveAndFlush(booking);
        var conflict = assertThrows(DataIntegrityViolationException.class,
                () -> bookings.saveAndFlush(reservation(court, start)));
        assertEquals(409, handler.handleDataIntegrityViolation(conflict).getStatusCode().value());
        assertThrows(IllegalStateException.class, () -> booking.addBookingItem(
                court, start.plusSeconds(7200), start.plusSeconds(10800), BigDecimal.ZERO));

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Instant cancelledAt = booking.getCreatedAt().plusSeconds(1).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        tx.executeWithoutResult(status -> {
            Booking saved = bookings.findById(booking.getId()).orElseThrow();
            assertThrows(IllegalArgumentException.class, () -> saved.cancel(saved.getCreatedAt().minusSeconds(1)));
            saved.cancel(cancelledAt);
            assertThrows(IllegalStateException.class, () -> saved.cancel(cancelledAt.plusSeconds(1)));
        });
        bookings.saveAndFlush(reservation(court, start));
        tx.executeWithoutResult(status -> {
            Booking history = bookings.findById(booking.getId()).orElseThrow();
            assertEquals(BookingStatus.CANCELLED, history.getStatus());
            assertEquals(cancelledAt, history.getCancelledAt());
            assertEquals(new BigDecimal("40.00"), history.getTotalPrice());
            assertEquals(2, history.getBookingItems().size());
            history.getBookingItems().forEach(item -> {
                assertSame(history, item.getBooking());
                assertFalse(item.isActive());
                assertEquals(new BigDecimal("20.00"), item.getItemPrice());
            });
        });
    }

    @Test
    void rejectedEditsLeaveStateIntact() {
        Court court = courts.findById(courtId).orElseThrow();
        Booking booking = reservation(court, NOW);
        assertThrows(UnsupportedOperationException.class, () -> booking.getBookingItems().clear());
        assertThrows(IllegalArgumentException.class, () -> booking.addBookingItem(
                court, NOW, NOW.plusSeconds(1800), BigDecimal.TEN));
        assertThrows(IllegalArgumentException.class, () -> booking.addBookingItem(
                court, NOW, NOW.plusSeconds(3600), BigDecimal.TEN.negate()));
        assertEquals(1, booking.getBookingItems().size());
        assertEquals(new BigDecimal("20.00"), booking.getTotalPrice());
        assertThrows(IllegalArgumentException.class, () -> court.updateDetails(
                "Changed", 2, court.getSportType(), BigDecimal.TEN.negate()));
        assertEquals("Court 1", court.getName());
        assertEquals(1, court.getNumber());
    }
}
