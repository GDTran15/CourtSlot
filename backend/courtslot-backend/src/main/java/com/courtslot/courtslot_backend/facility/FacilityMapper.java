package com.courtslot.courtslot_backend.facility;

import com.courtslot.courtslot_backend.facility.dto.request.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.response.FacilityResponse;
import com.courtslot.courtslot_backend.facility.model.Facility;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
public class FacilityMapper {

    public Facility toFacility(FacilityRequest request){
        return Facility.builder()
                .name(request.getName())
                .address(request.getAddress())
                .area(request.getArea())
                .timezone(request.getTimezone())
                       .build();
    }

    public FacilityResponse toFacilityResponse(Facility facility, UUID viewerId){
        return new FacilityResponse(
                facility.getId(),
                facility.getName(),
                facility.getAddress(),
                facility.getArea(),
                facility.getCreatedAt(),
                facility.getTimezone(),
                viewerId != null && viewerId.equals(facility.getOwner().getId()),
                facility.getStatus());
    }

}
