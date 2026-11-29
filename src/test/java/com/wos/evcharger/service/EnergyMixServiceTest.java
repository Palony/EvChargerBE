package com.wos.evcharger.service;

import com.wos.evcharger.client.EnergyMixClient;
import com.wos.evcharger.dto.DailyMixResponse;
import com.wos.evcharger.dto.GenerationMixDto;
import com.wos.evcharger.dto.IntervalDto;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnergyMixServiceTest {

    private final EnergyMixClient client = mock(EnergyMixClient.class);

    private EnergyMixService serviceAt(String instantUtc) {
        return new EnergyMixService(client, Clock.fixed(Instant.parse(instantUtc), ZoneOffset.UTC));
    }

    // ---------- getGenerationForNDays: zakres zapytania ----------

    @Test
    void winter_rangeStartsAtLondonMidnightWhichEqualsUtcMidnight() {
        serviceAt("2026-01-15T12:00:00Z").getGenerationForNDays(3);

        verifyRange("2026-01-15T00:00:00Z", "2026-01-18T00:00:00Z");
    }

    @Test
    void summer_rangeStartsAt23UtcOfPreviousDay() {
        serviceAt("2026-06-15T12:00:00Z").getGenerationForNDays(3);

        verifyRange("2026-06-14T23:00:00Z", "2026-06-17T23:00:00Z");
    }

    @Test
    void justAfterLondonMidnight_inSummer_todayIsAlreadyNextDay() {
        // 23:30 UTC 14.06 = 00:30 BST 15.06
        serviceAt("2026-06-14T23:30:00Z").getGenerationForNDays(1);

        verifyRange("2026-06-14T23:00:00Z", "2026-06-15T23:00:00Z");
    }

    @Test
    void autumnDstChange_rangeEndsAtLondonMidnight() {
        // 25.10.2026 – powrót na GMT, ta doba ma 25 h
        serviceAt("2026-10-24T12:00:00Z").getGenerationForNDays(3);

        verifyRange("2026-10-23T23:00:00Z", "2026-10-27T00:00:00Z");
    }

    @Test
    void springDstChange_rangeEndsAtLondonMidnight() {
        // 29.03.2026 – przejście na BST, ta doba ma 23 h
        serviceAt("2026-03-28T12:00:00Z").getGenerationForNDays(3);

        verifyRange("2026-03-28T00:00:00Z", "2026-03-30T23:00:00Z");
    }

    // ---------- getThreeDaysAverages ----------

    @Test
    void cleanEnergy_sumsOnlyCleanSourcesAndAveragesOverIntervals() {
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-01-15T00:00:00Z", Map.of("wind", 30f, "solar", 10f, "gas", 60f)),          // 40
                interval("2026-01-15T00:30:00Z", Map.of("nuclear", 20f, "biomass", 5f, "hydro", 5f,
                        "coal", 50f, "imports", 15f, "other", 5f))                                         // 30
        ));

        List<DailyMixResponse> result = serviceAt("2026-01-15T12:00:00Z").getThreeDaysAverages();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getCleanEnergy()).isEqualTo(35.0);
    }

    @Test
    void cleanEnergy_fuelNameIsCaseInsensitive() {
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-01-15T00:00:00Z", Map.of("Wind", 40f, "GAS", 60f))
        ));

        List<DailyMixResponse> result = serviceAt("2026-01-15T12:00:00Z").getThreeDaysAverages();

        assertThat(result.get(0).getCleanEnergy()).isEqualTo(40.0);
    }

    @Test
    void averageGeneration_isPerFuelAndRoundedToTwoDecimals() {
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-01-15T00:00:00Z", Map.of("wind", 10f, "gas", 90f)),
                interval("2026-01-15T00:30:00Z", Map.of("wind", 10f, "gas", 90f)),
                interval("2026-01-15T01:00:00Z", Map.of("wind", 11f, "gas", 89f))
        ));

        DailyMixResponse day = serviceAt("2026-01-15T12:00:00Z").getThreeDaysAverages().get(0);

        assertThat(day.getAverageGeneration())
                .containsEntry("wind", 10.33)
                .containsEntry("gas", 89.67);
        assertThat(day.getCleanEnergy()).isEqualTo(10.33);
    }

    @Test
    void groupsByLondonDate_andSortsChronologically() {
        // lato: 23:00 UTC to już kolejna doba w Londynie
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-06-16T23:00:00Z", Map.of("wind", 30f)),   // 17.06 UK
                interval("2026-06-14T23:00:00Z", Map.of("wind", 10f)),   // 15.06 UK
                interval("2026-06-15T22:30:00Z", Map.of("wind", 10f)),   // 15.06 UK (23:30 BST)
                interval("2026-06-15T23:00:00Z", Map.of("wind", 20f))    // 16.06 UK
        ));

        List<DailyMixResponse> result = serviceAt("2026-06-15T12:00:00Z").getThreeDaysAverages();

        assertThat(result).extracting(DailyMixResponse::getDate)
                .containsExactly("2026-06-15", "2026-06-16", "2026-06-17");
        assertThat(result).extracting(DailyMixResponse::getCleanEnergy)
                .containsExactly(10.0, 20.0, 30.0);
    }

    @Test
    void intervalsFromBeforeTodayAreSkipped() {
        // API zwraca też interwał kończący się na "from", czyli z poprzedniej doby
        when(client.getGeneration(any(), any())).thenReturn(List.of(
                interval("2026-01-14T23:30:00Z", Map.of("wind", 99f)),
                interval("2026-01-15T00:00:00Z", Map.of("wind", 10f))
        ));

        List<DailyMixResponse> result = serviceAt("2026-01-15T12:00:00Z").getThreeDaysAverages();

        assertThat(result).extracting(DailyMixResponse::getDate).containsExactly("2026-01-15");
        assertThat(result.get(0).getCleanEnergy()).isEqualTo(10.0);
    }

    @Test
    void intervalsWithMissingDataAreIgnored() {
        IntervalDto noMix = interval("2026-01-15T00:00:00Z", Map.of());
        noMix.setGenerationmix(null);
        IntervalDto noFrom = interval("2026-01-15T00:30:00Z", Map.of("wind", 99f));
        noFrom.setFrom(null);

        when(client.getGeneration(any(), any())).thenReturn(List.of(
                noMix,
                noFrom,
                interval("2026-01-15T01:00:00Z", Map.of("wind", 20f))
        ));

        List<DailyMixResponse> result = serviceAt("2026-01-15T12:00:00Z").getThreeDaysAverages();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getCleanEnergy()).isEqualTo(20.0);
    }

    @Test
    void emptyResponse_returnsEmptyList() {
        when(client.getGeneration(any(), any())).thenReturn(List.of());

        assertThat(serviceAt("2026-01-15T12:00:00Z").getThreeDaysAverages()).isEmpty();
    }

    // ---------- helpers ----------

    private void verifyRange(String expectedFromUtc, String expectedToUtc) {
        ArgumentCaptor<OffsetDateTime> from = ArgumentCaptor.forClass(OffsetDateTime.class);
        ArgumentCaptor<OffsetDateTime> to = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(client).getGeneration(from.capture(), to.capture());
        // porównujemy moment w czasie, nie offset
        assertThat(from.getValue().toInstant()).isEqualTo(Instant.parse(expectedFromUtc));
        assertThat(to.getValue().toInstant()).isEqualTo(Instant.parse(expectedToUtc));
    }

    private static OffsetDateTime utc(String instant) {
        return OffsetDateTime.parse(instant);
    }

    private static IntervalDto interval(String fromUtc, Map<String, Float> mix) {
        IntervalDto interval = new IntervalDto();
        interval.setFrom(utc(fromUtc));
        interval.setTo(utc(fromUtc).plusMinutes(30));

        List<GenerationMixDto> generation = new ArrayList<>();
        new LinkedHashMap<>(mix).forEach((fuel, perc) -> {
            GenerationMixDto g = new GenerationMixDto();
            g.setFuel(fuel);
            g.setPerc(perc);
            generation.add(g);
        });
        interval.setGenerationmix(generation);
        return interval;
    }
}
