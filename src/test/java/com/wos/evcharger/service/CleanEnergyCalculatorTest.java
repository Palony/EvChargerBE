package com.wos.evcharger.service;

import com.wos.evcharger.dto.IntervalDto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.wos.evcharger.service.CleanEnergyCalculator.averageCleanEnergy;
import static com.wos.evcharger.service.CleanEnergyCalculator.roundToTwoDecimals;
import static com.wos.evcharger.service.TestIntervals.interval;
import static org.assertj.core.api.Assertions.assertThat;

class CleanEnergyCalculatorTest {

    @Test
    void sumsOnlyCleanSourcesAndAveragesOverIntervals() {
        List<IntervalDto> intervals = List.of(
                interval("2026-01-15T00:00:00Z", Map.of("wind", 30f, "solar", 10f, "gas", 60f)),          // 40
                interval("2026-01-15T00:30:00Z", Map.of("nuclear", 20f, "biomass", 5f, "hydro", 5f,
                        "coal", 50f, "imports", 15f, "other", 5f)));                                        // 30

        assertThat(averageCleanEnergy(intervals)).isEqualTo(35.0);
    }

    @Test
    void fuelNameIsCaseInsensitive() {
        List<IntervalDto> intervals = List.of(interval("2026-01-15T00:00:00Z", Map.of("Wind", 40f, "GAS", 60f)));

        assertThat(averageCleanEnergy(intervals)).isEqualTo(40.0);
    }

    @Test
    void emptyOrNull_returnsZero() {
        assertThat(averageCleanEnergy(List.of())).isEqualTo(0.0);
        assertThat(averageCleanEnergy(null)).isEqualTo(0.0);
    }

    @Test
    void roundsToTwoDecimals() {
        assertThat(roundToTwoDecimals(10.333333)).isEqualTo(10.33);
        assertThat(roundToTwoDecimals(89.666667)).isEqualTo(89.67);
    }
}
