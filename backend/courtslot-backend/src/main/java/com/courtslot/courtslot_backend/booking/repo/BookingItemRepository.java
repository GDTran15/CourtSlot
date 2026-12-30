package com.courtslot.courtslot_backend.booking.repo;

import com.courtslot.courtslot_backend.booking.model.Booking;
import com.courtslot.courtslot_backend.booking.model.BookingItem;
import com.courtslot.courtslot_backend.booking.model.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface BookingItemRepository extends JpaRepository<BookingItem, UUID> {


    interface BookingInterval {
        Instant getStartsAt();
        Instant getEndsAt();
    }

    //find Unfinished booking
    @Query("""
    select bi from BookingItem bi
    where bi.court.facility.id = :facilityId
    and bi.booking.status = :status
    and  bi.endsAt > :now
""")
    List<BookingInterval> findUnfinishedIntervalsByFacility( @Param("facilityId") UUID facilityId,
                                                              @Param("status") BookingStatus status,
                                                             @Param("now") Instant now);

    @Query("""
    select exists (select 1 from BookingItem bi where bi.court.id
    = :courtId and bi.booking.status = :status and bi.startsAt < :endsAt
    and bi.endsAt > :startsAt)
""")
    boolean existsOverlappingBooking(@Param("courtId") UUID courtId,
                                     @Param("status") BookingStatus status,
                                     @Param("startsAt") Instant startsAt,
                                     @Param("endsAt") Instant endsAt);

    boolean existsByCourt_Facility_Id(UUID courtFacilityId);



    @Query("""
    SELECT CASE WHEN COUNT(bi) > 0 THEN true ELSE false END
    FROM BookingItem bi
    WHERE bi.court.facility.id = :facilityId
      AND bi.booking.status = :bookingStatus
      AND bi.endsAt > :now
    """)
    boolean existsUnfinishedBookingByFacility(
            @Param("facilityId") UUID facilityId,
            @Param("bookingStatus") BookingStatus bookingStatus,
            @Param("now") Instant now
    );

    @Query("""
    SELECT CASE WHEN COUNT(bi) > 0 THEN true ELSE false END
    FROM BookingItem bi
    WHERE bi.court.id = :courtId
      AND bi.booking.status = :bookingStatus
      AND bi.endsAt > :now
    """)
    boolean existsUnfinishedBookingByCourt(
            @Param("courtId") UUID courtId,
            @Param("bookingStatus") BookingStatus bookingStatus,
            @Param("now") Instant now
    );
    @Query("""
        select bi from BookingItem bi
        where bi.booking.status = :status
        and bi.startsAt < :closesAt
        and bi.endsAt > :opensAt
        and bi.court.id in :courtIds
""")
    List<BookingItem> findBookingItemByStatusAndCourtIdsAndTimeRange(@Param("courtIds") List<UUID> courtIds,
                                                             @Param("status") BookingStatus status,
                                                             @Param("opensAt") Instant opensAt,
                                                             @Param("closesAt") Instant closesAt);


}
