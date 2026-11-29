package com.wos.evcharger.controller;

import com.wos.evcharger.dto.DailyMixResponse;
import com.wos.evcharger.dto.OptimalWindowDto;
import com.wos.evcharger.service.EnergyMixService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Validated
public class EnergyMixController {

    private final EnergyMixService energyMixService;

    @GetMapping("/generation")
    public ResponseEntity<List<DailyMixResponse>> getEnergyMix() {
        List<DailyMixResponse> data = energyMixService.getThreeDaysAverages();
        return ResponseEntity.ok(data);
    }
}