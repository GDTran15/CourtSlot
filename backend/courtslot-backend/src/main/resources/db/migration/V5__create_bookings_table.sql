CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TYPE booking_status AS ENUM (
    'CONFIRMED',
    'CANCELLED'
);


CREATE TABLE bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id UUID NOT NULL,
    court_id UUID NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    status booking_status NOT NULL,
    total_price NUMERIC(12,2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cancelled_at TIMESTAMPTZ,

    CONSTRAINT fk_bookings_customer
        FOREIGN KEY (customer_id) REFERENCES app_users(id),

    CONSTRAINT fk_bookings_court
        FOREIGN KEY (court_id) REFERENCES courts(id),

    CONSTRAINT chk_bookings_time_range
        CHECK (starts_at < ends_at),

    CONSTRAINT chk_bookings_total_price
        CHECK (total_price >= 0),

    CONSTRAINT chk_bookings_cancellation
        CHECK (
            (status = 'CONFIRMED' AND cancelled_at IS NULL)
               OR
            (status = 'CANCELLED' AND cancelled_at IS NOT NULL)
            ),

    CONSTRAINT chk_bookings_cancelled_at
        CHECK (
            cancelled_at IS NULL
               OR cancelled_at >= created_at
            ),



      CONSTRAINT excl_bookings_no_overlap
          EXCLUDE USING gist (court_id WITH =,tstzrange(starts_at, ends_at, '[)') WITH &&)
           WHERE (status = 'CONFIRMED')
);

CREATE INDEX idx_bookings_customer_starts_at
    ON bookings (customer_id, starts_at DESC);

CREATE INDEX idx_bookings_court_starts_at
    ON bookings (court_id, starts_at);