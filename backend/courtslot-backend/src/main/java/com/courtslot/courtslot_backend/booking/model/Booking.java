package com.courtslot.courtslot_backend.booking.model;

import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.user.model.AppUser;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private AppUser customer;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(
            name = "status",
            nullable = false,
            columnDefinition = "booking_status"
    )
    private BookingStatus status;

    @Column(
            name = "total_price",
            nullable = false,
            precision = 12,
            scale = 2
    )
    private BigDecimal totalPrice;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @OneToMany(mappedBy = "booking", cascade = CascadeType.PERSIST)
    private List<BookingItem> bookingItems = new ArrayList<>();

    public Booking(AppUser customer, Instant createdAt) {
        this.createdAt = Objects.requireNonNull(createdAt);
        this.customer = Objects.requireNonNull(customer);
        this.status = BookingStatus.CONFIRMED;
        this.totalPrice = BigDecimal.ZERO;
    }

    public List<BookingItem> getBookingItems() {
        return Collections.unmodifiableList(bookingItems);
    }

    public void addBookingItem(Court court, Instant start, Instant end, BigDecimal itemPrice) {
        if (id != null || status != BookingStatus.CONFIRMED) {
            throw new IllegalStateException("Cannot modify a saved or cancelled booking");
        }
        BookingItem item = new BookingItem(this, court, start, end, itemPrice);
        bookingItems.add(item);
        totalPrice = totalPrice.add(item.getItemPrice());
    }

    @PrePersist
    private void requireItems() {
        if (bookingItems.isEmpty()) {
            throw new IllegalStateException("A booking must contain at least one item");
        }
    }

    public void cancel(Instant at) {
        Objects.requireNonNull(at);
        if (status != BookingStatus.CONFIRMED) {
            throw new IllegalStateException("Only confirmed bookings can be cancelled");
        }
        if (createdAt != null && at.isBefore(createdAt)) {
            throw new IllegalArgumentException("Cancellation cannot precede creation");
        }
        bookingItems.forEach(BookingItem::deactivate);
        status = BookingStatus.CANCELLED;
        cancelledAt = at;
    }
}
