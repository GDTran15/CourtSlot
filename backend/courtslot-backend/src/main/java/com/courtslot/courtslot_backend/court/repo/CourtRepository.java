package com.courtslot.courtslot_backend.court.repo;

import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.court.model.CourtStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface CourtRepository extends JpaRepository<Court, UUID> {

    @Query("select c.id from Court c where c.facility.id = :facilityId")
    List<UUID> findIdsByFacilityId(@Param("facilityId") UUID facilityId);


    boolean existsByIdAndStatus(UUID id, CourtStatus status);

    boolean existsByNumberAndFacility_Id(Integer number, UUID facilityId);

    boolean existsByNumberAndFacility_IdAndIdNot(Integer number, UUID facilityId, UUID id);

    @Query("select c.facility.id from Court c where c.id = :id")
    Optional<UUID> findFacilityIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Court c where c.id = :id")
    Optional<Court> findByIdForUpdate(@Param("id") UUID id);

    List<Court> findAllByFacility_IdOrderByNumberAsc(UUID facilityId);

    List<Court> findAllByStatusAndFacility_IdOrderByNumberAsc(CourtStatus status, UUID facilityId);

    List<Court> findAllByStatusAndFacility_Id(CourtStatus status, UUID facilityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    select c from Court c
    where c.id in :courtIds and c.facility.id = :facilityId
    order by c.id
""")
    List<Court> findAllByFacilityIdAndCourtIds(@Param("courtIds") List<UUID> courtIds,@Param("facilityId") UUID facilityId);
}
