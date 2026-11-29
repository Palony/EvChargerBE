package com.wos.evcharger.service;

import com.wos.evcharger.client.EnergyMixClient;
import com.wos.evcharger.dto.DailyMixResponse;
import com.wos.evcharger.dto.GenerationMixDto;
import com.wos.evcharger.dto.IntervalDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.wos.evcharger.service.CleanEnergyCalculator.averageCleanEnergy;
import static com.wos.evcharger.service.CleanEnergyCalculator.roundToTwoDecimals;

@Service
public class DailyMixService {

    private static final ZoneId UK_ZONE = ZoneId.of("Europe/London");

    private final EnergyMixClient energyMixClient;
    private final Clock clock;

    @Autowired
    public DailyMixService(EnergyMixClient energyMixClient) {
        this(energyMixClient, Clock.systemUTC());
    }

    DailyMixService(EnergyMixClient energyMixClient, Clock clock) {
        this.energyMixClient = energyMixClient;
        this.clock = clock;
    }

    public List<IntervalDto> getGenerationForNDays(int days) {
        ZonedDateTime startOfTodayUk = LocalDate.now(clock.withZone(UK_ZONE))
                .atStartOfDay(UK_ZONE);

        OffsetDateTime from = startOfTodayUk.toOffsetDateTime();
        OffsetDateTime to = startOfTodayUk.plusDays(days).toOffsetDateTime();

        return energyMixClient.getGeneration(from, to);
    }

    public List<DailyMixResponse> getThreeDaysAverages() {
        List<IntervalDto> rawIntervals = getGenerationForNDays(3);

        LocalDate todayUk = LocalDate.now(clock.withZone(UK_ZONE));

        Map<LocalDate, List<IntervalDto>> groupedByDay = rawIntervals.stream()
                .filter(i -> i.getFrom() != null && i.getGenerationmix() != null)
                .filter(i -> !i.getFrom()
                        .atZoneSameInstant(UK_ZONE)
                        .toLocalDate()
                        .isBefore(todayUk))
                .collect(Collectors.groupingBy(
                        i -> i.getFrom()
                                .atZoneSameInstant(UK_ZONE)
                                .toLocalDate()
                ));

        List<DailyMixResponse> finalResult = new ArrayList<>();


        for (Map.Entry<LocalDate, List<IntervalDto>> entry : groupedByDay.entrySet()) {
            LocalDate date = entry.getKey();
            List<IntervalDto> intervalsForThisDay = entry.getValue();

            List<GenerationMixDto> allFuelsForDay = intervalsForThisDay.stream()
                    .flatMap(i -> i.getGenerationmix().stream())
                    .toList();

            Map<String, Double> fuelAverages = allFuelsForDay.stream()
                    .collect(Collectors.groupingBy(
                            GenerationMixDto::getFuel,
                            Collectors.averagingDouble(GenerationMixDto::getPerc)
                    ));

            fuelAverages.replaceAll((fuel, average) -> roundToTwoDecimals(average));

            Double cleanEnergy = averageCleanEnergy(intervalsForThisDay);


            DailyMixResponse dailyResponse = new DailyMixResponse();
            dailyResponse.setDate(date.toString());
            dailyResponse.setCleanEnergy(cleanEnergy);
            dailyResponse.setAverageGeneration(fuelAverages);

            finalResult.add(dailyResponse);
        }

        finalResult.sort(Comparator.comparing(DailyMixResponse::getDate));

        return finalResult;
    }
}
