package com.wos.evcharger.service;

import com.wos.evcharger.client.EnergyMixClient;
import com.wos.evcharger.dto.IntervalDto;
import com.wos.evcharger.dto.OptimalWindowDto;
import com.wos.evcharger.exception.ExternalApiException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.wos.evcharger.service.TestIntervals.clockAt;
import static com.wos.evcharger.service.TestIntervals.interval;
import static com.wos.evcharger.service.TestIntervals.verifyRange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OptimalWindowServiceTest {

    private final EnergyMixClient client = mock(EnergyMixClient.class);

    private OptimalWindowService serviceAt(String instantUtc) {
        return new OptimalWindowService(client, clockAt(instantUtc));
    }

    // ---------- calculateOptimalWindow ----------

    @Test
    void picksWindowWithHighestCleanEnergy() {
        List<IntervalDto> intervals = List.of(
                interval("2026-01-15T10:00:00Z", Map.of("wind", 10f)),
                interval("2026-01-15T10:30:00Z", Map.of("wind", 80f)),
                interval("2026-01-15T11:00:00Z", Map.of("wind", 90f)),
                interval("2026-01-15T11:30:00Z", Map.of("wind", 20f)));

        OptimalWindowDto result = serviceAt("2026-01-15T09:00:00Z").calculateOptimalWindow(intervals, 1);

        assertThat(result.getFrom().toInstant()).isEqualTo(Instant.parse("2026-01-15T10:30:00Z"));
        assertThat(result.getTo().toInstant()).isEqualTo(Instant.parse("2026-01-15T11:30:00Z"));
        assertThat(result.getCleanEnergy()).isEqualTo(85.0);
    }

    @Test
    void skipsWindowsWithGapInData() {
        // brak interwału 11:00–11:30: najlepsze "okno" 10:30 + 11:30 nie jest ciągłe
        List<IntervalDto> intervals = List.of(
                interval("2026-01-15T10:00:00Z", Map.of("wind", 10f)),
                interval("2026-01-15T10:30:00Z", Map.of("wind", 90f)),
                interval("2026-01-15T11:30:00Z", Map.of("wind", 90f)),
                interval("2026-01-15T12:00:00Z", Map.of("wind", 50f)));

        OptimalWindowDto result = serviceAt("2026-01-15T09:00:00Z").calculateOptimalWindow(intervals, 1);

        assertThat(result.getFrom().toInstant()).isEqualTo(Instant.parse("2026-01-15T11:30:00Z"));
        assertThat(result.getCleanEnergy()).isEqualTo(70.0);
    }

    @Test
    void onTiePicksEarliest() {
        List<IntervalDto> intervals = List.of(
                interval("2026-01-15T10:00:00Z", Map.of("wind", 50f)),
                interval("2026-01-15T10:30:00Z", Map.of("wind", 50f)),
                interval("2026-01-15T11:00:00Z", Map.of("wind", 50f)));

        OptimalWindowDto result = serviceAt("2026-01-15T09:00:00Z").calculateOptimalWindow(intervals, 1);

        assertThat(result.getFrom().toInstant()).isEqualTo(Instant.parse("2026-01-15T10:00:00Z"));
    }

    @Test
    void invalidHours_throws() {
        OptimalWindowService service = serviceAt("2026-01-15T09:00:00Z");

        assertThatThrownBy(() -> service.calculateOptimalWindow(List.of(), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.calculateOptimalWindow(List.of(), -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void notEnoughData_throws() {
        List<IntervalDto> intervals = List.of(interval("2026-01-15T10:00:00Z", Map.of("wind", 50f)));

        assertThatThrownBy(() -> serviceAt("2026-01-15T09:00:00Z").calculateOptimalWindow(intervals, 1))
                .isInstanceOf(ExternalApiException.class);
    }

    // ---------- calculateOptimalWindowFromApi ----------

    @Test
    void fromApi_afterHalfHour_startsAtNextFullHour() {
        when(client.getGeneration(any(), any())).thenReturn(List.of());
        OptimalWindowService service = serviceAt("2026-01-15T10:40:00Z");

        assertThatThrownBy(() -> service.calculateOptimalWindowFromApi(1))
                .isInstanceOf(ExternalApiException.class);

        verifyRange(client, "2026-01-15T11:00:00Z", "2026-01-17T11:00:00Z");
    }

    @Test
    void fromApi_beforeHalfHour_startsAtHalfHour() {
        when(client.getGeneration(any(), any())).thenReturn(List.of());
        OptimalWindowService service = serviceAt("2026-01-15T10:10:00Z");

        assertThatThrownBy(() -> service.calculateOptimalWindowFromApi(1))
                .isInstanceOf(ExternalApiException.class);

        verifyRange(client, "2026-01-15T10:30:00Z", "2026-01-17T10:30:00Z");
    }

    @Test
    void fromApi_ignoresIntervalsThatAlreadyStarted() {
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-01-15T10:00:00Z", Map.of("wind", 100f)),
                interval("2026-01-15T10:30:00Z", Map.of("wind", 40f)),
                interval("2026-01-15T11:00:00Z", Map.of("wind", 60f))));

        OptimalWindowDto result = serviceAt("2026-01-15T10:10:00Z").calculateOptimalWindowFromApi(1);

        assertThat(result.getFrom().toInstant()).isEqualTo(Instant.parse("2026-01-15T10:30:00Z"));
        assertThat(result.getCleanEnergy()).isEqualTo(50.0);
    }
}
