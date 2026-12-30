package com.courtslot.courtslot_backend.facility.model;

import com.courtslot.courtslot_backend.exception.InvalidFacilityHoursException;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "facility_hours",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_facility_day",
                        columnNames = {"facility_id", "day_of_week"}
                )
        }
)
public class FacilityHour {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @Column(name = "day_of_week", nullable = false)
    private short dayOfWeek;

    @Column(name = "opens_at", nullable = false)
    @JdbcTypeCode(SqlTypes.LOCAL_TIME)
    private LocalTime opensAt;

    @Column(name = "closes_at", nullable = false)
    @JdbcTypeCode(SqlTypes.LOCAL_TIME)
    private LocalTime closesAt;

    public FacilityHour(Facility facility, short dayOfWeek, LocalTime opensAt, LocalTime closesAt) {
        this.facility = Objects.requireNonNull(facility);
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            throw new InvalidFacilityHoursException("Weekday must be between 1 and 7");
        }
        this.dayOfWeek = dayOfWeek;
        changeHours(opensAt, closesAt);
    }

    public void changeHours(LocalTime opensAt, LocalTime closesAt) {
        validateHours(opensAt, closesAt);
        this.opensAt = opensAt;
        this.closesAt = closesAt;
    }

    public static void validateHours(LocalTime opensAt, LocalTime closesAt) {
        if (opensAt == null || closesAt == null || !opensAt.isBefore(closesAt)) {
            throw new InvalidFacilityHoursException("Opening time must be before closing time on the same day");
        }
        if (opensAt.getNano() % 1000 != 0 || closesAt.getNano() % 1000 != 0) {
            throw new InvalidFacilityHoursException("Times must not exceed microsecond precision");
        }
    }
}
