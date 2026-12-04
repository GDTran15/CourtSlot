CREATE TABLE facilities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NOT NULL ,
    name VARCHAR(255) NOT NULL ,
    address VARCHAR(255) NOT NULL,
    area VARCHAR(64) NOT NULL ,
    timezone VARCHAR(64) NOT NULL ,
    status VARCHAR(255) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_facility_status
        CHECK (status IN ('ACTIVE', 'INACTIVE')),

    CONSTRAINT fk_owner_id FOREIGN KEY (owner_id)
                        REFERENCES app_users(id)
);


CREATE TABLE facility_hours (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    facility_id UUID NOT NULL  ,
    day_of_week SMALLINT NOT NULL  ,
    opens_at TIME NOT NULL ,
    closes_at TIME NOT NULL ,

    CONSTRAINT fk_hours_facility
        FOREIGN KEY (facility_id) REFERENCES facilities(id),

    CONSTRAINT chk_day_of_week
        CHECK (day_of_week BETWEEN 1 AND 7),

    CONSTRAINT uq_facility_day
        UNIQUE (facility_id, day_of_week),

    CONSTRAINT chk_opening_hours
        CHECK (opens_at < closes_at)


);