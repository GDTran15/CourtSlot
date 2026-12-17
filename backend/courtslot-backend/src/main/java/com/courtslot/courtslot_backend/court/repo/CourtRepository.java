package com.courtslot.courtslot_backend.court.repo;

import com.courtslot.courtslot_backend.court.model.Court;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface CourtRepository extends JpaRepository<Court, UUID> {


    boolean existsByNumberAndFacility_Id(Integer number, UUID facilityId);
}
