package com.wos.evcharger.service;

import com.wos.evcharger.TestcontainersConfig;
import com.wos.evcharger.dto.CreateReservationRequest;
import com.wos.evcharger.dto.ReservationDto;
import com.wos.evcharger.entity.Charger;
import com.wos.evcharger.entity.Reservation;
import com.wos.evcharger.entity.ReservationStatus;
import com.wos.evcharger.exception.ReservationConflictException;
import com.wos.evcharger.repository.ChargerRepository;
import com.wos.evcharger.repository.ReservationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Testy na prawdziwym Postgresie: sprawdzają ograniczenia z migracji V2, których mocki nie pokryją. */
@SpringBootTest
@Import(TestcontainersConfig.class)
class ReservationServiceIntegrationTest {

    @Autowired ReservationService service;
    @Autowired ChargerRepository chargerRepository;
    @Autowired ReservationRepository reservationRepository;

    private Charger charger;
    /** Jutro o pełnej godzinie, żeby start nigdy nie był w przeszłości. */
    private final OffsetDateTime base = OffsetDateTime.now(ZoneOffset.UTC).plusDays(1).truncatedTo(ChronoUnit.HOURS);

    @BeforeEach
    void setUp() {
        Charger c = new Charger();
        c.setCode("IT-01");
        c.setName("Test charger");
        c.setLocation("London");
        c.setPowerKw(50);
        charger = chargerRepository.save(c);
    }

    @AfterEach
    void tearDown() {
        reservationRepository.deleteAll();
        chargerRepository.deleteAll();
    }

    private CreateReservationRequest request(int startOffsetHours, int hours) {
        return new CreateReservationRequest(charger.getId(), base.plusHours(startOffsetHours), hours);
    }

    @Test
    void overlappingReservation_isRejectedWithConflict() {
        service.createReservation("client-a", request(0, 2));   // 00:00–02:00

        assertThatThrownBy(() -> service.createReservation("client-b", request(1, 2)))  // 01:00–03:00
                .isInstanceOf(ReservationConflictException.class);
    }

    @Test
    void backToBackReservations_areAllowed() {
        service.createReservation("client-a", request(0, 2));   // 00:00–02:00
        service.createReservation("client-b", request(2, 1));   // 02:00–03:00

        assertThat(reservationRepository.count()).isEqualTo(2);
    }

    @Test
    void cancelledReservation_freesTheSlot() {
        ReservationDto first = service.createReservation("client-a", request(0, 2));
        Reservation r = reservationRepository.findById(first.id()).orElseThrow();
        r.setStatus(ReservationStatus.CANCELLED);
        reservationRepository.save(r);

        ReservationDto second = service.createReservation("client-b", request(0, 2));

        assertThat(second.status()).isEqualTo(ReservationStatus.ACTIVE);
    }

    @Test
    void excludeConstraint_blocksOverlapEvenWhenServiceIsBypassed() {
        reservationRepository.saveAndFlush(reservation(0, 2));

        assertThatThrownBy(() -> reservationRepository.saveAndFlush(reservation(1, 2)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(e -> assertThat(sqlState(e)).isEqualTo("23P01"));
    }

    @Test
    void durationCheckConstraint_rejectsSevenHours() {
        assertThatThrownBy(() -> reservationRepository.saveAndFlush(reservation(0, 7)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(e -> assertThat(sqlState(e)).isEqualTo("23514"));  // check_violation
    }

    @Test
    void concurrentRequestsForSameSlot_exactlyOneSucceeds() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ReservationDto>> results = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                String client = "client-" + i;
                Callable<ReservationDto> task = () -> {
                    start.await();
                    return service.createReservation(client, request(0, 2));
                };
                results.add(pool.submit(task));
            }
            start.countDown();

            int ok = 0, conflicts = 0;
            for (Future<ReservationDto> f : results) {
                try {
                    f.get();
                    ok++;
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOf(ReservationConflictException.class);
                    conflicts++;
                }
            }

            assertThat(ok).isEqualTo(1);
            assertThat(conflicts).isEqualTo(threads - 1);
            assertThat(reservationRepository.count()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private Reservation reservation(int startOffsetHours, int hours) {
        Reservation r = new Reservation();
        r.setCharger(charger);
        r.setClientId("direct");
        r.setStartTime(base.plusHours(startOffsetHours).toInstant());
        r.setEndTime(base.plusHours(startOffsetHours + hours).toInstant());
        r.setStatus(ReservationStatus.ACTIVE);
        r.setCreatedAt(Instant.now());
        return r;
    }

    private static String sqlState(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}
