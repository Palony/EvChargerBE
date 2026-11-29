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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static com.wos.evcharger.service.TestIntervals.clockAt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ReservationServiceTest {

    private static final String NOW = "2026-01-15T10:00:00Z";
    private static final String CLIENT = "client-1";

    private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
    private final ChargerRepository chargerRepository = mock(ChargerRepository.class);
    private final ReservationService service =
            new ReservationService(reservationRepository, chargerRepository, clockAt(NOW));

    private Charger charger;

    @BeforeEach
    void setUp() {
        charger = new Charger();
        charger.setId(1L);
        charger.setCode("CH-01");
        when(chargerRepository.findById(1L)).thenReturn(Optional.of(charger));
        when(reservationRepository.saveAndFlush(any())).thenAnswer(inv -> {
            Reservation r = inv.getArgument(0);
            r.setId(100L);
            return r;
        });
    }

    private static CreateReservationRequest request(String start, Integer hours) {
        return new CreateReservationRequest(1L, start == null ? null : OffsetDateTime.parse(start), hours);
    }

    // ---------- poprawne utworzenie ----------

    @Test
    void createsActiveReservationWithEndComputedFromHours() {
        ReservationDto result = service.createReservation(CLIENT, request("2026-01-15T12:00:00Z", 3));

        ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
        verify(reservationRepository).saveAndFlush(captor.capture());
        Reservation saved = captor.getValue();

        assertThat(saved.getCharger()).isSameAs(charger);
        assertThat(saved.getClientId()).isEqualTo(CLIENT);
        assertThat(saved.getStartTime()).isEqualTo(Instant.parse("2026-01-15T12:00:00Z"));
        assertThat(saved.getEndTime()).isEqualTo(Instant.parse("2026-01-15T15:00:00Z"));
        assertThat(saved.getStatus()).isEqualTo(ReservationStatus.ACTIVE);
        assertThat(saved.getCreatedAt()).isEqualTo(Instant.parse(NOW));

        assertThat(result).isEqualTo(new ReservationDto(100L, 1L, "CH-01",
                Instant.parse("2026-01-15T12:00:00Z"), Instant.parse("2026-01-15T15:00:00Z"),
                ReservationStatus.ACTIVE));
    }

    @Test
    void storesStartInUtcRegardlessOfOffset() {
        // 13:00 w strefie +01:00 = 12:00 UTC
        service.createReservation(CLIENT, request("2026-01-15T13:00:00+01:00", 1));

        ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
        verify(reservationRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getStartTime()).isEqualTo(Instant.parse("2026-01-15T12:00:00Z"));
    }

    @Test
    void reservationStartingExactlyNowIsAllowed() {
        service.createReservation(CLIENT, request(NOW, 1));

        verify(reservationRepository).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 6})
    void acceptsBoundaryDurations(int hours) {
        service.createReservation(CLIENT, request("2026-01-15T12:00:00Z", hours));

        verify(reservationRepository).saveAndFlush(any());
    }

    // ---------- walidacja (400) ----------

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 7, 24})
    void rejectsDurationOutsideOneToSixHours(int hours) {
        assertThatThrownBy(() -> service.createReservation(CLIENT, request("2026-01-15T12:00:00Z", hours)))
                .isInstanceOf(InvalidReservationException.class);
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsStartInThePast() {
        assertThatThrownBy(() -> service.createReservation(CLIENT, request("2026-01-15T09:59:59Z", 1)))
                .isInstanceOf(InvalidReservationException.class)
                .hasMessageContaining("past");
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void acceptsStartOnTheLastDayOfTheMonthAhead() {
        // NOW = 15.01 10:00 UTC, więc ostatni dozwolony dzień to 15.02 (czas Londynu = UTC zimą).
        ReservationDto dto = service.createReservation(CLIENT, request("2026-02-15T23:00:00Z", 1));

        assertThat(dto.startTime()).isEqualTo(Instant.parse("2026-02-15T23:00:00Z"));
    }

    @Test
    void rejectsStartMoreThanOneMonthAhead() {
        assertThatThrownBy(() -> service.createReservation(CLIENT, request("2026-02-16T00:00:00Z", 1)))
                .isInstanceOf(InvalidReservationException.class)
                .hasMessageContaining("month ahead");
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void monthAheadLimitUsesLondonDate() {
        // 16.06 00:30 w Londynie (BST) to jeszcze 15.06 23:30 UTC; liczy się data w Londynie.
        ReservationService summerService =
                new ReservationService(reservationRepository, chargerRepository, clockAt("2026-05-15T10:00:00Z"));

        assertThatThrownBy(() -> summerService.createReservation(CLIENT, request("2026-06-15T23:30:00Z", 1)))
                .isInstanceOf(InvalidReservationException.class)
                .hasMessageContaining("month ahead");
    }

    @Test
    void rejectsMissingFields() {
        assertThatThrownBy(() -> service.createReservation(CLIENT, request(null, 1)))
                .isInstanceOf(InvalidReservationException.class);
        assertThatThrownBy(() -> service.createReservation(CLIENT, request("2026-01-15T12:00:00Z", null)))
                .isInstanceOf(InvalidReservationException.class);
        assertThatThrownBy(() -> service.createReservation(CLIENT,
                new CreateReservationRequest(null, OffsetDateTime.parse("2026-01-15T12:00:00Z"), 1)))
                .isInstanceOf(InvalidReservationException.class);
        assertThatThrownBy(() -> service.createReservation(CLIENT, null))
                .isInstanceOf(InvalidReservationException.class);
        verifyNoInteractions(reservationRepository);
    }

    @Test
    void rejectsMissingClientId() {
        assertThatThrownBy(() -> service.createReservation(null, request("2026-01-15T12:00:00Z", 1)))
                .isInstanceOf(InvalidReservationException.class);
        assertThatThrownBy(() -> service.createReservation("  ", request("2026-01-15T12:00:00Z", 1)))
                .isInstanceOf(InvalidReservationException.class);
        verifyNoInteractions(reservationRepository);
    }

    // ---------- brak ładowarki (404) ----------

    @Test
    void unknownCharger_throwsNotFound() {
        when(chargerRepository.findById(anyLong())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createReservation(CLIENT, request("2026-01-15T12:00:00Z", 1)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    // ---------- kolizje (409) ----------

    @Test
    void overlappingActiveReservation_throwsConflictWithoutSaving() {
        when(reservationRepository.existsByChargerIdAndStatusAndStartTimeBeforeAndEndTimeAfter(
                1L, ReservationStatus.ACTIVE,
                Instant.parse("2026-01-15T14:00:00Z"), Instant.parse("2026-01-15T12:00:00Z")))
                .thenReturn(true);

        assertThatThrownBy(() -> service.createReservation(CLIENT, request("2026-01-15T12:00:00Z", 2)))
                .isInstanceOf(ReservationConflictException.class);
        verify(reservationRepository, never()).saveAndFlush(any());
    }

    @Test
    void overlapCheckUsesHalfOpenRangeOnlyForActiveReservations() {
        service.createReservation(CLIENT, request("2026-01-15T12:00:00Z", 2));

        // istniejąca.start < 14:00 AND istniejąca.end > 12:00: rezerwacja kończąca się o 12:00 nie koliduje
        verify(reservationRepository).existsByChargerIdAndStatusAndStartTimeBeforeAndEndTimeAfter(
                1L, ReservationStatus.ACTIVE,
                Instant.parse("2026-01-15T14:00:00Z"), Instant.parse("2026-01-15T12:00:00Z"));
    }

    @Test
    void concurrentInsertRejectedByExcludeConstraint_throwsConflict() {
        // pre-check przeszedł, ale w międzyczasie ktoś inny zapisał rezerwację, więc baza rzuca 23P01
        doThrow(new DataIntegrityViolationException(
                "could not execute statement",
                new SQLException("conflicting key value violates exclusion constraint", "23P01")))
                .when(reservationRepository).saveAndFlush(any());

        assertThatThrownBy(() -> service.createReservation(CLIENT, request("2026-01-15T12:00:00Z", 1)))
                .isInstanceOf(ReservationConflictException.class);
    }

    @Test
    void otherIntegrityViolation_isNotMaskedAsConflict() {
        DataIntegrityViolationException fkViolation = new DataIntegrityViolationException(
                "could not execute statement",
                new SQLException("violates foreign key constraint", "23503"));
        doThrow(fkViolation).when(reservationRepository).saveAndFlush(any());

        assertThatThrownBy(() -> service.createReservation(CLIENT, request("2026-01-15T12:00:00Z", 1)))
                .isSameAs(fkViolation);
    }

    // ---------- anulowanie ----------

    private Reservation existing(ReservationStatus status) {
        Reservation r = new Reservation();
        r.setId(5L);
        r.setCharger(charger);
        r.setClientId(CLIENT);
        r.setStartTime(Instant.parse("2026-01-15T12:00:00Z"));
        r.setEndTime(Instant.parse("2026-01-15T13:00:00Z"));
        r.setStatus(status);
        return r;
    }

    @Test
    void cancel_ownActiveReservation_setsStatusCancelledWithoutDeleting() {
        Reservation r = existing(ReservationStatus.ACTIVE);
        when(reservationRepository.findByIdAndClientId(5L, CLIENT)).thenReturn(Optional.of(r));
        when(reservationRepository.save(r)).thenReturn(r);

        ReservationDto result = service.cancelReservation(CLIENT, 5L);

        assertThat(result.status()).isEqualTo(ReservationStatus.CANCELLED);
        verify(reservationRepository).save(r);
        verify(reservationRepository, never()).delete(any());
    }

    @Test
    void cancel_reservationOfAnotherClient_throwsNotFound() {
        // repozytorium szuka po (id, clientId), więc cudza rezerwacja = brak wyniku
        when(reservationRepository.findByIdAndClientId(5L, "intruder")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancelReservation("intruder", 5L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void cancel_alreadyCancelled_throwsConflict() {
        when(reservationRepository.findByIdAndClientId(5L, CLIENT))
                .thenReturn(Optional.of(existing(ReservationStatus.CANCELLED)));

        assertThatThrownBy(() -> service.cancelReservation(CLIENT, 5L))
                .isInstanceOf(ReservationConflictException.class);
        verify(reservationRepository, never()).save(any());
    }

    // ---------- pobieranie swoich rezerwacji ----------

    @Test
    void getReservations_returnsOnlyClientReservationsAsDto() {
        when(reservationRepository.findByClientIdOrderByStartTimeAsc(CLIENT))
                .thenReturn(List.of(existing(ReservationStatus.ACTIVE)));

        assertThat(service.getReservations(CLIENT)).containsExactly(new ReservationDto(5L, 1L, "CH-01",
                Instant.parse("2026-01-15T12:00:00Z"), Instant.parse("2026-01-15T13:00:00Z"),
                ReservationStatus.ACTIVE));
        verify(reservationRepository).findByClientIdOrderByStartTimeAsc(CLIENT);
    }

    @Test
    void getReservations_missingClientId_throwsBadRequest() {
        assertThatThrownBy(() -> service.getReservations(" "))
                .isInstanceOf(InvalidReservationException.class);
        verifyNoInteractions(reservationRepository);
    }

    // ---------- zajęte terminy (kalendarz) ----------

    @Test
    void occupiedSlots_returnsActiveNotFinishedReservationsWithoutIds() {
        when(reservationRepository.findByStatusAndEndTimeAfterOrderByStartTimeAsc(
                ReservationStatus.ACTIVE, Instant.parse(NOW)))
                .thenReturn(List.of(existing(ReservationStatus.ACTIVE)));

        assertThat(service.getOccupiedSlots(null)).containsExactly(new OccupiedSlotDto(1L,
                Instant.parse("2026-01-15T12:00:00Z"), Instant.parse("2026-01-15T13:00:00Z")));
    }

    @Test
    void occupiedSlots_withChargerId_filtersByCharger() {
        when(reservationRepository.findByChargerIdAndStatusAndEndTimeAfterOrderByStartTimeAsc(
                1L, ReservationStatus.ACTIVE, Instant.parse(NOW)))
                .thenReturn(List.of(existing(ReservationStatus.ACTIVE)));

        assertThat(service.getOccupiedSlots(1L)).hasSize(1);
        verify(reservationRepository, never()).findByStatusAndEndTimeAfterOrderByStartTimeAsc(any(), any());
    }
}
