package com.courtslot.courtslot_backend.facility;

import com.courtslot.courtslot_backend.facility.dto.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.FacilityResponse;
import com.courtslot.courtslot_backend.facility.model.Facility;
import org.springframework.stereotype.Service;

@Service
public class FacilityMapper {

    public Facility toFacility(FacilityRequest request){
        return Facility.builder()
                .name(request.name())
                .address(request.address())
                .area(request.area())
                .timezone(request.timezone())
                       .build();
    }

    public FacilityResponse toFacilityResponse(Facility facility){
        return new FacilityResponse(
                facility.getId(),
                facility.getName(),
                facility.getAddress(),
                facility.getArea(),
                facility.getCreatedAt());
    }

}
