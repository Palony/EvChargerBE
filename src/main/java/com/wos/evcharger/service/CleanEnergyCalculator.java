package com.wos.evcharger.service;

import com.wos.evcharger.dto.GenerationMixDto;
import com.wos.evcharger.dto.IntervalDto;

import java.util.List;

final class CleanEnergyCalculator {

    private static final List<String> cleanEnergySources = List.of("biomass", "nuclear", "hydro", "wind", "solar");

    private CleanEnergyCalculator() {
    }

    static double averageCleanEnergy(List<IntervalDto> intervals) {
        if (intervals == null || intervals.isEmpty()) {
            return 0.0;
        }
        double totalCleanPercentageInWindow = 0.0;

        for (IntervalDto interval : intervals) {
            if (interval.getGenerationmix() == null) continue;

            for (GenerationMixDto mix : interval.getGenerationmix()) {
                if (cleanEnergySources.contains(mix.getFuel().toLowerCase())) {
                    totalCleanPercentageInWindow += mix.getPerc();
                }
            }
        }

        double average = totalCleanPercentageInWindow / intervals.size();

        return roundToTwoDecimals(average);
    }

    static double roundToTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
