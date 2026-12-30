package com.courtslot.courtslot_backend.facility.model;

import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.user.model.AppUser;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

@Builder
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Entity
@Table(name = "facilities", uniqueConstraints = @UniqueConstraint(
        name = "uq_facilities_name_address", columnNames = {"name", "address"}))
public class Facility {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String address;

    @Column(nullable = false, length = 64)
    private String area;

    @Column(nullable = false, length = 64)
    private String timezone;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FacilityStatus status = FacilityStatus.ACTIVE;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private AppUser owner;

    public boolean isActive() {
        return status == FacilityStatus.ACTIVE;
    }

    public void activate() {
        status = FacilityStatus.ACTIVE;
    }

    public void deactivate() {
        status = FacilityStatus.INACTIVE;
    }

    public boolean isOwnedBy(UUID userId) {
        return userId != null && userId.equals(owner.getId());
    }

    public void updateDetails(String name, String address, String area) {
        if (name != null && !name.isBlank()) this.name = name;
        if (address != null && !address.isBlank()) this.address = address;
        if (area != null && !area.isBlank()) this.area = area;
    }

    public void changeTimezone(String timezone) {
        ZoneId.of(timezone);
        this.timezone = timezone;
    }
}
