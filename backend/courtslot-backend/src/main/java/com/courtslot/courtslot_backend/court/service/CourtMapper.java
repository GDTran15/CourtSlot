package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import com.courtslot.courtslot_backend.court.dto.response.CourtResponse;
import com.courtslot.courtslot_backend.court.model.Court;
import com.courtslot.courtslot_backend.facility.model.Facility;
import org.springframework.stereotype.Component;

@Component
public class CourtMapper {

    public Court toCourt(CourtRequest request, Facility facility){
        return Court.builder()
                    .facility(facility)
                    .name(request.name())
                    .number(request.number())
                    .sportType(request.sportType())
                    .pricePerHour(request.pricePerHour())
                    .build();
    }

    public CourtResponse toResponse(Court court){
        return new CourtResponse(
                court.getId(),
                court.getName(),
                court.getNumber(),
                court.getPricePerHour()
        );
    }

}
