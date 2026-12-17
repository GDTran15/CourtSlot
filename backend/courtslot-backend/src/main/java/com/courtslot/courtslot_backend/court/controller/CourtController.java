package com.courtslot.courtslot_backend.court.controller;

import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import com.courtslot.courtslot_backend.court.dto.response.CourtResponse;
import com.courtslot.courtslot_backend.court.service.CourtService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/court")
@RequiredArgsConstructor
public class CourtController {

    private final CourtService courtService;

    @PostMapping("/facility/{facilityId}")
    public ResponseEntity<Void> createCourt(@Valid @RequestBody CourtRequest courtRequest,
                                            @AuthenticationPrincipal Jwt jwt,
                                            @PathVariable UUID facilityId){
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        UUID id = courtService.createCourt(courtRequest,ownerId,facilityId);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/v1/court/{id}")
                .buildAndExpand(id).toUri();
        return ResponseEntity.created(location).build();
    }

    @GetMapping("/facility/{facilityId}")
    public ResponseEntity<List<CourtResponse>> getFacilityCourt(@PathVariable UUID facilityId){
        return ResponseEntity.ok(courtService.findFacilityCourts(facilityId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CourtResponse> getCourt(@PathVariable UUID id) {
        return ResponseEntity.ok(courtService.findCourt(id));
    }

}
