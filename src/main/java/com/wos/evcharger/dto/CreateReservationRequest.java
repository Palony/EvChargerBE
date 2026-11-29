package com.wos.evcharger.dto;

import java.time.OffsetDateTime;

public record CreateReservationRequest(
        Long chargerId,
        OffsetDateTime startTime,
        Integer hours
) {
}
