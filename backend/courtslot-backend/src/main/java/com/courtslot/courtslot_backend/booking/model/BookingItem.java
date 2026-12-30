package com.courtslot.courtslot_backend.booking.model;

import com.courtslot.courtslot_backend.court.model.Court;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "booking_items")
public class BookingItem {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY,optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "court_id", nullable = false)
    private Court court;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

    @Column(
            name = "item_price",
            nullable = false,
            precision = 12,
            scale = 2
    )
    private BigDecimal itemPrice;

    BookingItem(Booking booking, Court court, Instant start, Instant end, BigDecimal itemPrice) {
        if (!hasValidDuration(start, end) || itemPrice.signum() < 0) {
            throw new IllegalArgumentException("Invalid booking interval or price");
        }
        this.booking = Objects.requireNonNull(booking);
        this.court = Objects.requireNonNull(court);
        this.startsAt = start;
        this.endsAt = end;
        this.itemPrice = itemPrice;
    }

    public static boolean hasValidDuration(Instant start, Instant end) {
        Duration duration = Duration.between(start, end);
        return end.isAfter(start) && duration.equals(Duration.ofHours(duration.toHours()));
    }

    void deactivate() {
        isActive = false;
    }
}
