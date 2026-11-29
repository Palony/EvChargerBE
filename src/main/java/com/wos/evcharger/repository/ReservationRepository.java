package com.wos.evcharger.repository;

import com.wos.evcharger.entity.Reservation;
import com.wos.evcharger.entity.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    /**
     * Czy na ładowarce istnieje rezerwacja o danym statusie nachodząca na przedział [start, end).
     * Warunek: istniejąca.start < end AND istniejąca.end > start, więc rezerwacje "styk w styk"
     * nie kolidują, tak samo jak w ograniczeniu EXCLUDE (tstzrange '[)').
     */
    boolean existsByChargerIdAndStatusAndStartTimeBeforeAndEndTimeAfter(
            Long chargerId, ReservationStatus status, Instant end, Instant start);
}
