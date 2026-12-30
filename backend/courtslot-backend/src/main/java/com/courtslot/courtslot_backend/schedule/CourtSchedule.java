package com.courtslot.courtslot_backend.schedule;

import com.courtslot.courtslot_backend.booking.model.BookingItem;
import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import com.courtslot.courtslot_backend.booking.repo.BookingItemRepository;
import com.courtslot.courtslot_backend.court.model.CourtBlackout;
import com.courtslot.courtslot_backend.court.repo.CourtBlackoutRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class CourtSchedule {
    private final CourtBlackoutRepository courtBlackoutRepository;
    private final BookingItemRepository bookingItemRepository;

    public Map<UUID, List<TimeRange>> loadBlockedTimes(List<UUID> courtIds, TimeRange hours) {
        if (courtIds.isEmpty()) {
            return Map.of();
        }

        Map<UUID, List<TimeRange>> blocked = new HashMap<>();
        List<CourtBlackout> blackouts = courtBlackoutRepository.findActiveBlackoutsByCourtIdsAndTimeRange(
                courtIds, hours.start(), hours.end());
        for (CourtBlackout blackout : blackouts) {
            blocked.computeIfAbsent(blackout.getCourt().getId(), id -> new ArrayList<>())
                    .add(new TimeRange(blackout.getStartsAt(), blackout.getEndsAt()));
        }

        List<BookingItem> bookingItems = bookingItemRepository.findBookingItemByStatusAndCourtIdsAndTimeRange(
                courtIds, BookingStatus.CONFIRMED, hours.start(), hours.end());
        for (BookingItem bookingItem : bookingItems) {
            blocked.computeIfAbsent(bookingItem.getCourt().getId(), id -> new ArrayList<>())
                    .add(new TimeRange(bookingItem.getStartsAt(), bookingItem.getEndsAt()));
        }
        return blocked;
    }

    public record TimeRange(
            Instant start,
            Instant end) {
        public boolean overlaps(TimeRange other) {
            return start.isBefore(other.end) && end.isAfter(other.start);
        }
    }
}
