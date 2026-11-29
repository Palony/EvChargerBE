package com.wos.evcharger.repository;

import com.wos.evcharger.entity.Reservation;
import com.wos.evcharger.entity.ReservationStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    /**
     * Czy na ładowarce istnieje rezerwacja o danym statusie nachodząca na przedział [start, end).
     * Warunek: istniejąca.start < end AND istniejąca.end > start, więc rezerwacje "styk w styk"
     * nie kolidują, tak samo jak w ograniczeniu EXCLUDE (tstzrange '[)').
     */
    boolean existsByChargerIdAndStatusAndStartTimeBeforeAndEndTimeAfter(
            Long chargerId, ReservationStatus status, Instant end, Instant start);

    /** Rezerwacja tylko jeśli należy do danego klienta; ładowarka dociągana od razu (potrzebna w DTO). */
    @EntityGraph(attributePaths = "charger")
    Optional<Reservation> findByIdAndClientId(Long id, String clientId);

    @EntityGraph(attributePaths = "charger")
    List<Reservation> findByClientIdOrderByStartTimeAsc(String clientId);

    /** Rezerwacje, które jeszcze się nie skończyły (endTime > now). */
    List<Reservation> findByStatusAndEndTimeAfterOrderByStartTimeAsc(ReservationStatus status, Instant now);

    List<Reservation> findByChargerIdAndStatusAndEndTimeAfterOrderByStartTimeAsc(
            Long chargerId, ReservationStatus status, Instant now);
}
