package com.wos.evcharger.service;

import com.wos.evcharger.client.EnergyMixClient;
import com.wos.evcharger.dto.GenerationMixDto;
import com.wos.evcharger.dto.IntervalDto;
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
import static org.mockito.Mockito.verify;

/** Wspólne pomocnicze metody dla testów serwisów. */
final class TestIntervals {

    private TestIntervals() {
    }

    static Clock clockAt(String instantUtc) {
        return Clock.fixed(Instant.parse(instantUtc), ZoneOffset.UTC);
    }

    static IntervalDto interval(String fromUtc, Map<String, Float> mix) {
        IntervalDto interval = new IntervalDto();
        interval.setFrom(OffsetDateTime.parse(fromUtc));
        interval.setTo(OffsetDateTime.parse(fromUtc).plusMinutes(30));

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

    /** Sprawdza zakres zapytania do API, porównując moment w czasie, a nie offset. */
    static void verifyRange(EnergyMixClient client, String expectedFromUtc, String expectedToUtc) {
        ArgumentCaptor<OffsetDateTime> from = ArgumentCaptor.forClass(OffsetDateTime.class);
        ArgumentCaptor<OffsetDateTime> to = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(client).getGeneration(from.capture(), to.capture());
        assertThat(from.getValue().toInstant()).isEqualTo(Instant.parse(expectedFromUtc));
        assertThat(to.getValue().toInstant()).isEqualTo(Instant.parse(expectedToUtc));
    }
}
