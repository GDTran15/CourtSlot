package com.courtslot.courtslot_backend.court.repo;

import com.courtslot.courtslot_backend.court.model.CourtBlackout;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
