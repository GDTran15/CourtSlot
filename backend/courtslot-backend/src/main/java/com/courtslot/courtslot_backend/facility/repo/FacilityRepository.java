package com.courtslot.courtslot_backend.facility.repo;

import com.courtslot.courtslot_backend.facility.model.Facility;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FacilityRepository extends JpaRepository<Facility, UUID> {


    boolean existsByNameAndAddress(String name, String address);


}
