package com.courtslot.courtslot_backend.facility.controller;

import com.courtslot.courtslot_backend.facility.dto.request.FacilityChangeStatusRequest;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityRequest;
import com.courtslot.courtslot_backend.facility.dto.request.FacilityHoursRequest;
import com.courtslot.courtslot_backend.facility.dto.response.FacilityHoursResponse;
import com.courtslot.courtslot_backend.facility.dto.response.FacilityResponse;
import com.courtslot.courtslot_backend.facility.service.FacilityService;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import com.courtslot.courtslot_backend.support.OnCreate;
import com.courtslot.courtslot_backend.support.OnUpdate;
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
    public ResponseEntity<Void> createFacility(@Validated(OnCreate.class) @RequestBody FacilityRequest request, @AuthenticationPrincipal Jwt jwt) {
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        UUID id = facilityService.createFacility(request, ownerId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
        return ResponseEntity.created(location).build();
    }

    @GetMapping()
    public PagedModel<FacilityResponse> getFacilityList(@PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)// coi cai nay
                                                        Pageable pageable, @AuthenticationPrincipal Jwt jwt) {
        List<String> roles = jwt == null ? List.of() : jwt.getClaimAsStringList("roles");
        UUID viewerId = roles != null && roles.contains("ROLE_OWNER")
                ? UUID.fromString(jwt.getClaimAsString("user_id")) : null;
        return new PagedModel<>(facilityService.getActiveFacilities(pageable, viewerId));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<FacilityResponse> updateFacility(@PathVariable UUID id, @Validated(OnUpdate.class) @RequestBody FacilityRequest request,
                                                           @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(facilityService.updateFacility(id, request, UUID.fromString(jwt.getClaimAsString("user_id"))));
    }

    @GetMapping("/{id}")
    public ResponseEntity<FacilityResponse> publicViewFacilityDetails(@PathVariable UUID id) {
        return ResponseEntity.ok(facilityService.getFacility(id));
    }

    @GetMapping("/owner/facilities")
    public PagedModel<FacilityResponse> getOwnerFacilities(
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
                                                                   Pageable pageable,
            @AuthenticationPrincipal Jwt jwt) {
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        return new PagedModel<>(facilityService.getOwnFacilities(pageable, ownerId));
    }


    @PatchMapping("/{id}/status")
    public ResponseEntity<Void> changeStatus(@Valid @RequestBody FacilityChangeStatusRequest request, @PathVariable UUID id,
                                           @AuthenticationPrincipal Jwt jwt){
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        facilityService.changeFacilityStatus(request, id, ownerId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/hours")
    public ResponseEntity<List<FacilityHoursResponse>> getFacilityHours(@PathVariable UUID id){
        return ResponseEntity.ok(facilityService.getFacilityHours(id));
    }

    @PutMapping("/{id}/hours")
    public ResponseEntity<List<FacilityHoursResponse>> replaceFacilityHours(
            @PathVariable UUID id,
            @Valid @RequestBody List<@Valid FacilityHoursRequest> request,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(facilityService.replaceFacilityHours(
                id, request, UUID.fromString(jwt.getClaimAsString("user_id"))));
    }

}
