package com.wos.evcharger.service;

import com.wos.evcharger.client.EnergyMixClient;
import com.wos.evcharger.dto.IntervalDto;
import com.wos.evcharger.dto.OptimalWindowDto;
import com.wos.evcharger.exception.ExternalApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static com.wos.evcharger.service.CleanEnergyCalculator.averageCleanEnergy;

@Service
public class OptimalWindowService {

    private static final ZoneId UK_ZONE = ZoneId.of("Europe/London");

    private final EnergyMixClient energyMixClient;
    private final Clock clock;

    @Autowired
    public OptimalWindowService(EnergyMixClient energyMixClient) {
        this(energyMixClient, Clock.systemUTC());
    }

    OptimalWindowService(EnergyMixClient energyMixClient, Clock clock) {
        this.energyMixClient = energyMixClient;
        this.clock = clock;
    }

    private List<IntervalDto> getGenerationForNext48Hours() {
        OffsetDateTime now = OffsetDateTime.now(clock.withZone(UK_ZONE));

        OffsetDateTime from = now.truncatedTo(ChronoUnit.HOURS)
                .plusMinutes(now.getMinute() < 30 ? 30 : 60);

        OffsetDateTime to = from.plusDays(2);

        return energyMixClient.getGeneration(from, to);
    }

    public OptimalWindowDto calculateOptimalWindow(List<IntervalDto> intervals, int hours) {
        if (hours < 1) {
            throw new IllegalArgumentException("Hours must be at least 1");
        }
        if (intervals == null) {
            throw new ExternalApiException("No data for optimal window");
        }

        int windowSize = hours * 2;

        double maxCleanEnergy = -1;
        OffsetDateTime bestFrom = null;
        OffsetDateTime bestTo = null;

        for (int i = 0; i <= intervals.size() - windowSize; i++) {

            List<IntervalDto> window = intervals.subList(i, i + windowSize);

            if (!isContinous(window)) continue;

            double avg = averageCleanEnergy(window);

            if (avg > maxCleanEnergy) {
                maxCleanEnergy = avg;
                bestFrom = window.getFirst().getFrom();
                bestTo = window.getLast().getTo();
            }
        }

        if (bestFrom == null) {
            throw new ExternalApiException("Not enough continuous data for " + hours + "h window");
        }

        OptimalWindowDto result = new OptimalWindowDto();
        result.setFrom(bestFrom);
        result.setTo(bestTo);
        result.setCleanEnergy(maxCleanEnergy);

        return result;
    }

    public OptimalWindowDto calculateOptimalWindowFromApi(int hours) {
        OffsetDateTime now = OffsetDateTime.now(clock);

        List<IntervalDto> intervals = getGenerationForNext48Hours().stream()
                .filter(i -> i.getFrom() != null && !i.getFrom().isBefore(now))
                .toList();
        return calculateOptimalWindow(intervals, hours);
    }

    private boolean isContinous(List<IntervalDto> intervals) {
        for (int i = 0; i < intervals.size() -1 ; i++) {
            if (intervals.get(i).getGenerationmix() == null || intervals.get(i+1).getGenerationmix() == null) return false;

            OffsetDateTime currentTo = intervals.get(i).getTo();
            OffsetDateTime nextFrom = intervals.get(i+1).getFrom();
            if (currentTo == null || nextFrom == null || !currentTo.isEqual(nextFrom)) return false;
        }
        return true;
    }
}
