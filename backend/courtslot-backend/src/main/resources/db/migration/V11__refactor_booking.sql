ALTER TABLE bookings
DROP CONSTRAINT excl_bookings_no_overlap,
    DROP CONSTRAINT fk_bookings_court,
    DROP CONSTRAINT chk_bookings_time_range;


DROP INDEX idx_bookings_customer_starts_at;
DROP INDEX idx_bookings_court_starts_at;


ALTER TABLE bookings
    DROP COLUMN court_id,
    DROP COLUMN starts_at,
    DROP COLUMN ends_at;



CREATE INDEX idx_bookings_customer_created_at
    ON bookings (customer_id, created_at DESC);



