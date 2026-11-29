package com.wos.evcharger.controller;

import com.wos.evcharger.dto.DailyMixResponse;
import com.wos.evcharger.dto.OptimalWindowDto;
import com.wos.evcharger.service.DailyMixService;
import com.wos.evcharger.service.OptimalWindowService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Validated
public class EnergyMixController {

    private final DailyMixService dailyMixService;
    private final OptimalWindowService optimalWindowService;

    @GetMapping("/generation")
    public ResponseEntity<List<DailyMixResponse>> getEnergyMix() {
        List<DailyMixResponse> data = dailyMixService.getThreeDaysAverages();
        return ResponseEntity.ok(data);
    }

    @GetMapping("/optimal-Window")
    public ResponseEntity<OptimalWindowDto> getOptimalWindow(@RequestParam
                                                             @Min(value = 1, message = "Length of window should be minimum 1")
                                                             @Max(value = 6, message = "Length of window should be maximum 6 ")
                                                             int hours) {
        OptimalWindowDto optimalWindowDto = optimalWindowService.calculateOptimalWindowFromApi(hours);
        return ResponseEntity.ok(optimalWindowDto);
    }
}