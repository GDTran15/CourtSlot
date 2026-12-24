package com.courtslot.courtslot_backend.facility.repo;

import com.courtslot.courtslot_backend.facility.model.FacilityHour;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FacilityHoursRepository extends JpaRepository<FacilityHour, UUID> {

    List<FacilityHour> findAllByFacility_Id(UUID facilityId);

    Optional<FacilityHour> findByDayOfWeekAndFacility_Id(short dayOfWeek, UUID facilityId);
}
