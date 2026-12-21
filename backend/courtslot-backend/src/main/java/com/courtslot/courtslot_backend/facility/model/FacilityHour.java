package com.courtslot.courtslot_backend.facility.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalTime;
import java.util.UUID;

@Builder
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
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
}
