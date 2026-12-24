package com.courtslot.courtslot_backend.court.repo;

import com.courtslot.courtslot_backend.court.model.CourtBlackout;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.security.core.parameters.P;

public interface CourtBlackoutRepository extends JpaRepository<CourtBlackout, UUID> {
    // Timezone changes must also account for deleted blackout history.
    boolean existsByCourt_Facility_Id(UUID facilityId);

    List<CourtBlackout> findByCourt_IdAndDeletedAtIsNullOrderByStartsAtAsc(UUID courtId);

    Optional<CourtBlackout> findByIdAndCourt_IdAndDeletedAtIsNull(UUID id, UUID courtId);

    @Query("""
            select exists (select 1 from CourtBlackout b
                where b.court.id = :courtId and b.deletedAt is null
                  and b.startsAt < :end and b.endsAt > :start)
            """)
    boolean existsOverlappingBlackout(@Param("courtId") UUID courtId,
                                      @Param("start") Instant start, @Param("end") Instant end);

    @Query("""
        select c from CourtBlackout c
        where c.deletedAt is null
        and c.startsAt < :closesAt
        and  c.endsAt > :opensAt
        and c.court.id in :courtIds
""")
    List<CourtBlackout> findActiveBlackoutsByCourtIdsAndTimeRange(@Param("courtIds") List<UUID> courtIds,
                                                                  @Param("opensAt") Instant opensAt,
                                                                  @Param("closesAt") Instant closesAt);
}
