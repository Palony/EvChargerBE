package com.wos.evcharger.dto;

import java.time.Instant;

/** Zajęty termin ładowarki, celowo bez id rezerwacji i clientId (to cudze dane). */
public record OccupiedSlotDto(
        Long chargerId,
        Instant startTime,
        Instant endTime
) {
}
