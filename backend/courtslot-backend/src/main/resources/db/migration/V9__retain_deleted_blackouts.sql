ALTER TABLE court_blackouts ADD COLUMN deleted_at TIMESTAMPTZ;

ALTER TABLE court_blackouts DROP CONSTRAINT excl_court_blackouts_no_overlap;
ALTER TABLE court_blackouts ADD CONSTRAINT excl_court_blackouts_no_overlap
    EXCLUDE USING gist (court_id WITH =, tstzrange(starts_at, ends_at, '[)') WITH &&)
    WHERE (deleted_at IS NULL);
