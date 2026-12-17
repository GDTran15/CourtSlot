package com.courtslot.courtslot_backend.court.service;

import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import com.courtslot.courtslot_backend.court.model.Court;
import org.springframework.stereotype.Component;

@Component
public class CourtMapper {

    public Court toCourt(CourtRequest request){
        return Court.builder()
                    .name(request.name())
                    .number(request.number())
                    .sportType(request.sportType())
                    .pricePerHour(request.pricePerHour())
                    .build();
    }

}
