package com.wos.evcharger.service;

import com.wos.evcharger.dto.ChargerDto;
import com.wos.evcharger.entity.Charger;
import com.wos.evcharger.repository.ChargerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ChargerService {

    private final ChargerRepository chargerRepository;

    public List<ChargerDto> getAllChargers() {
        return chargerRepository.findAll(Sort.by("code")).stream()
                .map(ChargerService::toDto)
                .toList();
    }

    private static ChargerDto toDto(Charger c) {
        return new ChargerDto(c.getId(), c.getCode(), c.getName(), c.getLocation(), c.getPowerKw());
    }
}
