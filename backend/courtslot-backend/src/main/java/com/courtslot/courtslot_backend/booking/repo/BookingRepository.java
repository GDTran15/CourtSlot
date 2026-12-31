package com.courtslot.courtslot_backend.booking.repo;

import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.user.model.AppUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    @Query("""
            select distinct i.court.facility.id from BookingItem i
            where i.booking.id = :bookingId and i.booking.customer.id = :customerId
            """)
    Optional<UUID> findFacilityIdByBookingIdAndCustomerId(UUID bookingId, UUID customerId);

    Optional<Booking> findByIdAndCustomer_Id(UUID id, UUID customerId);

    @EntityGraph(attributePaths = "bookingItems.court.facility")
    Optional<Booking> findDetailsByIdAndCustomer_Id(UUID id, UUID customerId);

    Page<Booking> findAllByCustomer(AppUser customer, Pageable pageable);
}
