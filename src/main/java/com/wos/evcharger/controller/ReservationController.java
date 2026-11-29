package com.wos.evcharger.controller;

import com.wos.evcharger.dto.CreateReservationRequest;
import com.wos.evcharger.dto.ReservationDto;
import com.wos.evcharger.service.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping
    public ResponseEntity<ReservationDto> createReservation(@RequestBody CreateReservationRequest request) {
        ReservationDto created = reservationService.createReservation(currentUserProvider.getClientId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
