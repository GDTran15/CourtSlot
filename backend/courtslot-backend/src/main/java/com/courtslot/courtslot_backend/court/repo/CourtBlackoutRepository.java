package com.courtslot.courtslot_backend.court.repo;

import com.courtslot.courtslot_backend.court.model.CourtBlackout;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourtBlackoutRepository extends JpaRepository<CourtBlackout, UUID> {
    boolean existsByCourt_Facility_Id(UUID facilityId);
}
