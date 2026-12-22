package com.courtslot.courtslot_backend.court.controller;

import com.courtslot.courtslot_backend.court.dto.request.BlackoutRequest;
import com.courtslot.courtslot_backend.court.dto.request.CourtChangeStatusRequest;
import com.courtslot.courtslot_backend.court.dto.request.CourtRequest;
import com.courtslot.courtslot_backend.court.dto.response.BlackoutResponse;
import com.courtslot.courtslot_backend.court.dto.response.CourtResponse;
import com.courtslot.courtslot_backend.court.dto.response.OwnerCourtResponse;
import com.courtslot.courtslot_backend.court.service.BlackoutService;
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
    private final BlackoutService blackoutService;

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

    @PutMapping("/{id}")
    public ResponseEntity<CourtResponse> updateCourt(@Valid @RequestBody CourtRequest request,
                                                     @AuthenticationPrincipal Jwt jwt,
                                                     @PathVariable UUID id) {
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        return ResponseEntity.ok(courtService.updateCourt(request, ownerId, id));
    }

    @GetMapping("/owner/facility/{facilityId}")
    public ResponseEntity<List<OwnerCourtResponse>> getOwnerCourts(
            @PathVariable UUID facilityId, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(courtService.findOwnerCourts(facilityId,
                UUID.fromString(jwt.getClaimAsString("user_id"))));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<CourtResponse> changeCourtStatus(@PathVariable UUID id,
                                                          @Valid @RequestBody CourtChangeStatusRequest request,
                                                          @AuthenticationPrincipal Jwt jwt) {
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        return ResponseEntity.ok(courtService.changeStatus(request, id, ownerId));
    }

    @PostMapping("/{id}/blackouts")
    public ResponseEntity<Void> createBlackout(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                               @Valid @RequestBody BlackoutRequest request) {
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        UUID blackoutId = blackoutService.createBlackout(id, ownerId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{blackoutId}")
                .buildAndExpand(blackoutId).toUri();
        return ResponseEntity.created(location).build();
    }

    @GetMapping("/{id}/blackouts")
    public ResponseEntity<List<BlackoutResponse>> getBlackoutList(@PathVariable UUID id,
                                                                   @AuthenticationPrincipal Jwt jwt) {
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        return ResponseEntity.ok(blackoutService.getBlackoutList(id, ownerId));
    }

    @DeleteMapping("/{id}/blackouts/{blackoutId}")
    public ResponseEntity<Void> deleteBlackout(@PathVariable UUID id, @PathVariable UUID blackoutId,
                                                @AuthenticationPrincipal Jwt jwt) {
        UUID ownerId = UUID.fromString(jwt.getClaimAsString("user_id"));
        blackoutService.deleteBlackout(id, blackoutId, ownerId);
        return ResponseEntity.noContent().build();
    }


}
