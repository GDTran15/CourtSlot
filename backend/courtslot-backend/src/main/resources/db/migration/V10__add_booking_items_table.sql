CREATE EXTENSION IF NOT EXISTS btree_gist;

-- 1. Create booking_items table
CREATE TABLE booking_items (
       id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

       booking_id UUID NOT NULL,
       court_id UUID NOT NULL,

       starts_at TIMESTAMPTZ NOT NULL,
       ends_at TIMESTAMPTZ NOT NULL,

       item_price NUMERIC(12, 2) NOT NULL,

       is_active BOOLEAN NOT NULL DEFAULT TRUE,

       CONSTRAINT fk_booking_items_booking
           FOREIGN KEY (booking_id)
               REFERENCES bookings(id),

       CONSTRAINT fk_booking_items_court
           FOREIGN KEY (court_id)
               REFERENCES courts(id),

       CONSTRAINT chk_booking_items_time_range
           CHECK (ends_at > starts_at),

       CONSTRAINT chk_booking_items_price
           CHECK (item_price >= 0),

       CONSTRAINT excl_booking_items_no_overlap
           EXCLUDE USING gist (
            court_id WITH =,
            tstzrange(starts_at, ends_at, '[)') WITH &&
        )
        WHERE (is_active)
);



CREATE INDEX idx_booking_items_court_starts_at
    ON booking_items (court_id, starts_at);

CREATE INDEX idx_booking_items_booking_id
    ON booking_items (booking_id);

