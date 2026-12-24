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

    interface BookingInterval {
        Instant getStartsAt();
        Instant getEndsAt();
    }


    //find Unfininsed booking
    @Query("""
            select b.startsAt as startsAt, b.endsAt as endsAt from Booking b
            where b.court.facility.id = :facilityId and b.status = :status and b.endsAt > :now
            """)
    List<BookingInterval> findUnfinishedIntervalsByFacility(
            @Param("facilityId") UUID facilityId,
            @Param("status") BookingStatus status,
            @Param("now") Instant now);

    @Query("""
            select exists (select 1 from Booking b
                where b.court.id = :courtId and b.status = :status
                  and b.startsAt < :end and b.endsAt > :start)
            """)
    boolean existsOverlappingBooking(@Param("courtId") UUID courtId, @Param("status") BookingStatus status,
                                     @Param("start") Instant start, @Param("end") Instant end);

    boolean existsByCourt_Facility_Id(UUID facilityId);

    @Query("""
    SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END
    FROM Booking b
    JOIN b.court c
    JOIN c.facility f
    WHERE f.id = :facilityId
      AND b.status = :bookingStatus
      AND b.endsAt > :now
    """)
    boolean existsUnfinishedBookingByFacility(
            @Param("facilityId") UUID facilityId,
            @Param("bookingStatus") BookingStatus bookingStatus,
            @Param("now") Instant now
    );

    @Query("""
    SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END
    FROM Booking b
    JOIN b.court c
    WHERE c.id = :courtId
      AND b.status = :bookingStatus
      AND b.endsAt > :now
    """)
    boolean existsUnfinishedBookingByCourt(
            @Param("courtId") UUID courtId,
            @Param("bookingStatus") BookingStatus bookingStatus,
            @Param("now") Instant now
    );
    @Query("""
        select b from Booking b
        where b.status = :status
        and b.startsAt < :closesAt
        and b.endsAt > :opensAt
        and b.court.id in :courtIds
""")
    List<Booking> findBookingByStatusAndCourtIdsAndTimeRange(@Param("courtIds") List<UUID> courtIds,
                                                                  @Param("status") BookingStatus status,
                                                                  @Param("opensAt") Instant opensAt,
                                                                  @Param("closesAt") Instant closesAt);

}
