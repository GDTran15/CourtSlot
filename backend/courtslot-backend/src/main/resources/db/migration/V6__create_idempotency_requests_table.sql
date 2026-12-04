CREATE TYPE idempotency_status AS ENUM (
    'PROCESSING',
    'COMPLETED'
);

CREATE TABLE idempotency_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    request_key VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    booking_id UUID,
    status idempotency_status NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_idempotency_requests_user
        FOREIGN KEY (user_id) REFERENCES app_users(id),

    CONSTRAINT fk_idempotency_requests_booking
        FOREIGN KEY (booking_id) REFERENCES bookings(id),

    CONSTRAINT uq_idempotency_user_request_key
        UNIQUE (user_id, request_key),

    CONSTRAINT uq_idempotency_booking
        UNIQUE (booking_id),

    CONSTRAINT chk_idempotency_status
        CHECK (
            (status = 'PROCESSING' AND booking_id IS NULL)
                OR
            (status = 'COMPLETED' AND booking_id IS NOT NULL)
            )
);