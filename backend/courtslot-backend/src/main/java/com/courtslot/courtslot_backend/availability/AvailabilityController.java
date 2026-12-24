package com.courtslot.courtslot_backend.availability;

import com.courtslot.courtslot_backend.availability.dto.response.AvailabilityResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/facilities")
@RequiredArgsConstructor
public class AvailabilityController {

    private final AvailabilityService availabilityService;

    @GetMapping("/{facilityId}/availability")
    public ResponseEntity<AvailabilityResponse> getFacilityAvailability(
            @RequestParam LocalDate date, @PathVariable UUID facilityId) {
        return ResponseEntity.ok(availabilityService.getFacilityAvailability(date, facilityId));
    }
}
