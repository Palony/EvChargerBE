package com.wos.evcharger.service;

import com.wos.evcharger.client.EnergyMixClient;
import com.wos.evcharger.dto.DailyMixResponse;
import com.wos.evcharger.dto.IntervalDto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.wos.evcharger.service.TestIntervals.clockAt;
import static com.wos.evcharger.service.TestIntervals.interval;
import static com.wos.evcharger.service.TestIntervals.verifyRange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DailyMixServiceTest {

    private final EnergyMixClient client = mock(EnergyMixClient.class);

    private DailyMixService serviceAt(String instantUtc) {
        return new DailyMixService(client, clockAt(instantUtc));
    }

    // ---------- getGenerationForNDays: zakres zapytania ----------

    @Test
    void winter_rangeStartsAtLondonMidnightWhichEqualsUtcMidnight() {
        serviceAt("2026-01-15T12:00:00Z").getGenerationForNDays(3);

        verifyRange(client, "2026-01-15T00:00:00Z", "2026-01-18T00:00:00Z");
    }

    @Test
    void summer_rangeStartsAt23UtcOfPreviousDay() {
        serviceAt("2026-06-15T12:00:00Z").getGenerationForNDays(3);

        verifyRange(client, "2026-06-14T23:00:00Z", "2026-06-17T23:00:00Z");
    }

    @Test
    void justAfterLondonMidnight_inSummer_todayIsAlreadyNextDay() {
        // 23:30 UTC 14.06 = 00:30 BST 15.06
        serviceAt("2026-06-14T23:30:00Z").getGenerationForNDays(1);

        verifyRange(client, "2026-06-14T23:00:00Z", "2026-06-15T23:00:00Z");
    }

    @Test
    void autumnDstChange_rangeEndsAtLondonMidnight() {
        // 25.10.2026 – powrót na GMT, ta doba ma 25 h
        serviceAt("2026-10-24T12:00:00Z").getGenerationForNDays(3);

        verifyRange(client, "2026-10-23T23:00:00Z", "2026-10-27T00:00:00Z");
    }

    @Test
    void springDstChange_rangeEndsAtLondonMidnight() {
        // 29.03.2026 – przejście na BST, ta doba ma 23 h
        serviceAt("2026-03-28T12:00:00Z").getGenerationForNDays(3);

        verifyRange(client, "2026-03-28T00:00:00Z", "2026-03-30T23:00:00Z");
    }

    // ---------- getThreeDaysAverages ----------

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
}
