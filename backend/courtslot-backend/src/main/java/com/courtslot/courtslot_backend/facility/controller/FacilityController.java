package com.courtslot.courtslot_backend.facility.controller;

import com.courtslot.courtslot_backend.facility.dto.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.FacilityResponse;
import com.courtslot.courtslot_backend.facility.service.FacilityService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController()
@RequestMapping("/api/v1/facility")
@RequiredArgsConstructor
public class FacilityController {

    private final FacilityService facilityService;

    @PostMapping()
    public ResponseEntity<Void> createFacility(@Valid @RequestBody FacilityRequest request, @AuthenticationPrincipal Jwt jwt){
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        UUID id = facilityService.createFacility(request,ownerId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(location).build();
    }

    @GetMapping()
    public PagedModel<FacilityResponse> getFacilityList(@PageableDefault(size = 20,sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
                                                              Pageable pageable){
        return new PagedModel<>(facilityService.getFacilities(pageable));
    }
}
