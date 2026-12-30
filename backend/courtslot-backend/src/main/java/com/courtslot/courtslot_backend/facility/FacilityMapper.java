package com.courtslot.courtslot_backend.facility;

import com.courtslot.courtslot_backend.facility.dto.request.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.response.FacilityResponse;
import com.courtslot.courtslot_backend.facility.model.Facility;
import com.courtslot.courtslot_backend.user.model.AppUser;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
public class FacilityMapper {

    public Facility toFacility(FacilityRequest request, AppUser owner){
        return Facility.builder()
                .owner(owner)
                .name(request.name())
                .address(request.address())
                .area(request.area())
                .timezone(request.timezone())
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
                facility.isOwnedBy(viewerId),
                facility.getStatus());
    }

}
