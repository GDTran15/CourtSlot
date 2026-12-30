package com.courtslot.courtslot_backend.booking.model;

import com.courtslot.courtslot_backend.user.model.AppUser;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SourceType;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "idempotency_requests",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_idempotency_user_request_key",
                        columnNames = {"user_id", "request_key"}
                )
        }
)
public class IdempotencyRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Column(name = "request_key", nullable = false, length = 255)
    private String requestKey;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", unique = true)
    private Booking booking;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(
            nullable = false,
            columnDefinition = "idempotency_status"
    )
    private IdempotencyStatus status;

    @CreationTimestamp(source = SourceType.DB)
    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    public IdempotencyRequest(AppUser user, String requestKey, String requestHash) {
        this.user = Objects.requireNonNull(user);
        this.requestKey = Objects.requireNonNull(requestKey);
        this.requestHash = Objects.requireNonNull(requestHash);
        this.status = IdempotencyStatus.PROCESSING;
    }

    public void complete(Booking booking) {
        if (status != IdempotencyStatus.PROCESSING) {
            throw new IllegalStateException("Request already completed");
        }
        this.booking = Objects.requireNonNull(booking);
        status = IdempotencyStatus.COMPLETED;
    }
}
