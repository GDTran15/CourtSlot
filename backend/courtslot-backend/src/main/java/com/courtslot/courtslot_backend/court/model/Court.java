package com.courtslot.courtslot_backend.court.model;

import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.booking.model.BookingItem;
import com.courtslot.courtslot_backend.facility.model.Facility;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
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


    @OneToMany(mappedBy = "court")
    private List<BookingItem> bookingItems;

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
}