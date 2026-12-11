ALTER TABLE facilities
    ADD CONSTRAINT uq_facilities_name_address UNIQUE (name, address);
