CREATE TABLE courts(
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    facility_id UUID NOT NULL,
    name VARCHAR(255) NOT NULL,
    number INTEGER NOT NULL ,
    sport_type VARCHAR(50),
    status VARCHAR(50) DEFAULT 'ACTIVE',
    price_per_hour NUMERIC(12,2) NOT NULL ,
    created_at TIMESTAMPTZ DEFAULT current_timestamp,
    updated_at TIMESTAMPTZ DEFAULT current_timestamp,

    CONSTRAINT uq_facility_number
                   UNIQUE (facility_id,number),

    CONSTRAINT fk_court_facility
                   FOREIGN KEY (facility_id) REFERENCES
                   facilities(id),

    CONSTRAINT chk_court_number
                   check ( number > 0 ),

    CONSTRAINT chk_court_price
                   check ( price_per_hour >= 0 )
);

CREATE TABLE court_blackouts(
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    court_id UUID NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    reason VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ DEFAULT current_timestamp,

    CONSTRAINT fk_court_court_blackout
                    FOREIGN KEY (court_id) REFERENCES
                         courts(id),

    CONSTRAINT chk_start_end
                            check ( starts_at < ends_at )
);
