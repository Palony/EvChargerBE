package com.wos.evcharger.dto;

import com.wos.evcharger.entity.ReservationStatus;

import java.time.Instant;

/** Celowo bez clientId: nie zwracamy identyfikatorów użytkowników. */
public record ReservationDto(
        Long id,
        Long chargerId,
        String chargerCode,
        Instant startTime,
        Instant endTime,
        ReservationStatus status
) {
}
