package com.courtslot.courtslot_backend;

import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.booking.model.IdempotencyRequest;
import com.courtslot.courtslot_backend.booking.model.IdempotencyStatus;
import com.courtslot.courtslot_backend.court.model.CourtBlackout;
import com.courtslot.courtslot_backend.exception.InvalidFacilityHoursException;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.facility.model.FacilityHour;
import com.courtslot.courtslot_backend.token.model.RefreshToken;
import com.courtslot.courtslot_backend.user.model.AppUser;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class EntityTransitionTest {
    @Test
    void invalidHoursLeaveBothBoundariesUnchanged() {
        var hours = new FacilityHour(Facility.builder().build(), (short) 1, LocalTime.MIN, LocalTime.NOON);
        assertThrows(InvalidFacilityHoursException.class,
                () -> hours.changeHours(LocalTime.of(17, 0), LocalTime.of(16, 0)));
        assertEquals(LocalTime.MIN, hours.getOpensAt());
        assertEquals(LocalTime.NOON, hours.getClosesAt());
    }

    @Test
    void repeatDeletionCannotRewriteHistory() {
        var blackout = CourtBlackout.builder().build();
        blackout.softDelete(Instant.EPOCH);
        assertThrows(IllegalStateException.class, () -> blackout.softDelete(Instant.EPOCH.plusSeconds(1)));
        assertEquals(Instant.EPOCH, blackout.getDeletedAt());
    }

    @Test
    void completionBindsExactlyOneBooking() {
        var user = AppUser.builder().build();
        var request = new IdempotencyRequest(user, "key", "hash");
        assertEquals(IdempotencyStatus.PROCESSING, request.getStatus());
        assertNull(request.getBooking());
        var booking = new Booking(user, Instant.EPOCH);
        request.complete(booking);
        assertThrows(IllegalStateException.class, () -> request.complete(new Booking(user, Instant.EPOCH)));
        assertEquals(IdempotencyStatus.COMPLETED, request.getStatus());
        assertSame(booking, request.getBooking());
    }

    @Test
    void tokenExpiresAtTheExactBoundary() {
        var token = RefreshToken.builder().expiresAt(Instant.EPOCH).build();
        assertTrue(token.isValidAt(Instant.EPOCH.minusNanos(1)));
        assertFalse(token.isValidAt(Instant.EPOCH));
    }
}
