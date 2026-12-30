package com.courtslot.courtslot_backend.court.model;

import com.courtslot.courtslot_backend.booking.model.BookingItem;
import com.courtslot.courtslot_backend.facility.model.Facility;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "courts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_facility_number",
                        columnNames = {"facility_id", "number"}
                )
        }
)
public class Court {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;


    @Builder.Default
    @OneToMany(mappedBy = "court")
    private List<BookingItem> bookingItems = new ArrayList<>();

    @Column(nullable = false, length = 255)
    private String name;

    @Column(nullable = false)
    private Integer number;

    @Enumerated(EnumType.STRING)
    @Column(name = "sport_type", length = 50)
    private SportType sportType;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(length = 50)
    private CourtStatus status = CourtStatus.ACTIVE;

    @Column(
            name = "price_per_hour",
            nullable = false,
            precision = 12,
            scale = 2
    )
    private BigDecimal pricePerHour;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public boolean isActive() {
        return status == CourtStatus.ACTIVE;
    }

    public void activate() {
        status = CourtStatus.ACTIVE;
    }

    public void deactivate() {
        status = CourtStatus.INACTIVE;
    }

    public List<BookingItem> getBookingItems() {
        return Collections.unmodifiableList(bookingItems);
    }

    public void updateDetails(String name, int number, SportType sportType, BigDecimal pricePerHour) {
        if (name == null || name.isBlank() || number <= 0 || sportType == null
                || pricePerHour == null || pricePerHour.signum() < 0) {
            throw new IllegalArgumentException("Invalid court details");
        }
        this.name = name;
        this.number = number;
        this.sportType = sportType;
        this.pricePerHour = pricePerHour;
    }
}
