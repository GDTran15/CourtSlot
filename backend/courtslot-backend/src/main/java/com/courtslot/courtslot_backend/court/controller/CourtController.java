package com.courtslot.courtslot_backend.court.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/court/")
public class CourtController {


    @PostMapping("/facility/{facilityId}")
    public ResponseEntity<Void> createCourt(){

    }

}
