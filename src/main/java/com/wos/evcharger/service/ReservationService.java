package com.wos.evcharger.service;

import com.wos.evcharger.dto.CreateReservationRequest;
import com.wos.evcharger.dto.OccupiedSlotDto;
import com.wos.evcharger.dto.ReservationDto;
import com.wos.evcharger.entity.Charger;
import com.wos.evcharger.entity.Reservation;
import com.wos.evcharger.entity.ReservationStatus;
import com.wos.evcharger.exception.InvalidReservationException;
import com.wos.evcharger.exception.ReservationConflictException;
import com.wos.evcharger.exception.ResourceNotFoundException;
import com.wos.evcharger.repository.ChargerRepository;
import com.wos.evcharger.repository.ReservationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class ReservationService {

    static final int MIN_HOURS = 1;
    static final int MAX_HOURS = 6;
    /** Rezerwacja może zaczynać się najpóźniej w dniu "dziś + 1 miesiąc" (czas Londynu). */
    static final int MAX_MONTHS_AHEAD = 1;

    private static final ZoneId UK_ZONE = ZoneId.of("Europe/London");

    /** SQLSTATE PostgreSQL dla naruszenia ograniczenia EXCLUDE. */
    private static final String EXCLUSION_VIOLATION = "23P01";

    private final ReservationRepository reservationRepository;
    private final ChargerRepository chargerRepository;
    private final Clock clock;

    @Autowired
    public ReservationService(ReservationRepository reservationRepository, ChargerRepository chargerRepository) {
        this(reservationRepository, chargerRepository, Clock.systemUTC());
    }

    ReservationService(ReservationRepository reservationRepository, ChargerRepository chargerRepository, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.chargerRepository = chargerRepository;
        this.clock = clock;
    }

    public ReservationDto createReservation(String clientId, CreateReservationRequest request) {
        validate(clientId, request);

        Instant start = request.startTime().toInstant();
        Instant end = start.plus(Duration.ofHours(request.hours()));

        Charger charger = chargerRepository.findById(request.chargerId())
                .orElseThrow(() -> new ResourceNotFoundException("Charger " + request.chargerId() + " not found"));

        if (reservationRepository.existsByChargerIdAndStatusAndStartTimeBeforeAndEndTimeAfter(
                charger.getId(), ReservationStatus.ACTIVE, end, start)) {
            throw overlapConflict();
        }

        Reservation reservation = new Reservation();
        reservation.setCharger(charger);
        reservation.setClientId(clientId);
        reservation.setStartTime(start);
        reservation.setEndTime(end);
        reservation.setStatus(ReservationStatus.ACTIVE);
        reservation.setCreatedAt(Instant.now(clock));

        Reservation saved;
        try {
            saved = reservationRepository.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException e) {
            if (isExclusionViolation(e)) {
                throw overlapConflict();
            }
            throw e;
        }

        return toDto(saved);
    }

    /** Wszystkie rezerwacje klienta (także anulowane), od najwcześniejszej. */
    public List<ReservationDto> getReservations(String clientId) {
        if (clientId == null || clientId.isBlank()) {
            throw new InvalidReservationException("Client id is required");
        }
        return reservationRepository.findByClientIdOrderByStartTimeAsc(clientId).stream()
                .map(ReservationService::toDto)
                .toList();
    }

    public List<OccupiedSlotDto> getOccupiedSlots(Long chargerId) {
        Instant now = Instant.now(clock);
        List<Reservation> reservations = chargerId == null
                ? reservationRepository.findByStatusAndEndTimeAfterOrderByStartTimeAsc(ReservationStatus.ACTIVE, now)
                : reservationRepository.findByChargerIdAndStatusAndEndTimeAfterOrderByStartTimeAsc(
                        chargerId, ReservationStatus.ACTIVE, now);

        return reservations.stream()
                .map(r -> new OccupiedSlotDto(r.getCharger().getId(), r.getStartTime(), r.getEndTime()))
                .toList();
    }

    /** Anulowanie = zmiana statusu na CANCELLED, rekord zostaje w bazie. */
    public ReservationDto cancelReservation(String clientId, Long reservationId) {
        if (clientId == null || clientId.isBlank()) {
            throw new InvalidReservationException("Client id is required");
        }
        // Cudza rezerwacja = 404, żeby nie zdradzać, że istnieje.
        Reservation reservation = reservationRepository.findByIdAndClientId(reservationId, clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation " + reservationId + " not found"));

        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            throw new ReservationConflictException("Reservation is already cancelled");
        }

        reservation.setStatus(ReservationStatus.CANCELLED);
        return toDto(reservationRepository.save(reservation));
    }

    private void validate(String clientId, CreateReservationRequest request) {
        if (clientId == null || clientId.isBlank()) {
            throw new InvalidReservationException("Client id is required");
        }
        if (request == null) {
            throw new InvalidReservationException("Reservation data is required");
        }
        if (request.chargerId() == null) {
            throw new InvalidReservationException("Charger id is required");
        }
        if (request.startTime() == null) {
            throw new InvalidReservationException("Start time is required");
        }
        if (request.hours() == null || request.hours() < MIN_HOURS || request.hours() > MAX_HOURS) {
            throw new InvalidReservationException(
                    "Reservation must last from " + MIN_HOURS + " to " + MAX_HOURS + " full hours");
        }
        if (request.startTime().toInstant().isBefore(Instant.now(clock))) {
            throw new InvalidReservationException("Reservation cannot start in the past");
        }
        LocalDate latestStartDay = LocalDate.now(clock.withZone(UK_ZONE)).plusMonths(MAX_MONTHS_AHEAD);
        LocalDate startDay = request.startTime().atZoneSameInstant(UK_ZONE).toLocalDate();
        if (startDay.isAfter(latestStartDay)) {
            throw new InvalidReservationException(
                    "Reservation can start at most " + MAX_MONTHS_AHEAD + " month ahead (latest " + latestStartDay + ")");
        }
    }

    private static boolean isExclusionViolation(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && EXCLUSION_VIOLATION.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    private static ReservationConflictException overlapConflict() {
        return new ReservationConflictException("Charger is already reserved in this time slot");
    }

    private static ReservationDto toDto(Reservation r) {
        return new ReservationDto(
                r.getId(),
                r.getCharger().getId(),
                r.getCharger().getCode(),
                r.getStartTime(),
                r.getEndTime(),
                r.getStatus());
    }
}
