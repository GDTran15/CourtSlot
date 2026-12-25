package com.courtslot.courtslot_backend.booking.repo;

import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {



}
