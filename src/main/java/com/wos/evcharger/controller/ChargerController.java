package com.wos.evcharger.controller;

import com.wos.evcharger.dto.ChargerDto;
import com.wos.evcharger.service.ChargerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/chargers")
@RequiredArgsConstructor
public class ChargerController {

    private final ChargerService chargerService;

    @GetMapping
    public ResponseEntity<List<ChargerDto>> getChargers() {
        return ResponseEntity.ok(chargerService.getAllChargers());
    }
}
