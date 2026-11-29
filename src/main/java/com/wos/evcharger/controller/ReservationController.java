package com.wos.evcharger.controller;

import com.wos.evcharger.dto.CreateReservationRequest;
import com.wos.evcharger.dto.OccupiedSlotDto;
import com.wos.evcharger.dto.ReservationDto;
import com.wos.evcharger.service.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping
    public ResponseEntity<List<ReservationDto>> getMyReservations() {
        return ResponseEntity.ok(reservationService.getReservations(currentUserProvider.getClientId()));
    }

    @GetMapping("/occupied")
    public ResponseEntity<List<OccupiedSlotDto>> getOccupiedSlots(@RequestParam(required = false) Long chargerId) {
        return ResponseEntity.ok(reservationService.getOccupiedSlots(chargerId));
    }

    @PostMapping
    public ResponseEntity<ReservationDto> createReservation(@RequestBody CreateReservationRequest request) {
        ReservationDto created = reservationService.createReservation(currentUserProvider.getClientId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<ReservationDto> cancelReservation(@PathVariable Long id) {
        return ResponseEntity.ok(reservationService.cancelReservation(currentUserProvider.getClientId(), id));
    }
}
