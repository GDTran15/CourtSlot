package com.courtslot.courtslot_backend.facility.repo;

import com.courtslot.courtslot_backend.facility.FacilityStatus;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.user.model.AppUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FacilityRepository extends JpaRepository<Facility, UUID> {


    boolean existsByNameAndAddress(String name, String address);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from Facility f where f.id = :id")
    Optional<Facility> findByIdForUpdate(@Param("id") UUID id);

    Page<Facility> findAllByOwner(AppUser owner, Pageable pageable);

    Page<Facility> findAllByStatus(FacilityStatus status, Pageable pageable);


    boolean existsByIdAndOwner_Id(UUID id, UUID ownerId);

    boolean existsByIdAndStatus(UUID id, FacilityStatus status);
}
