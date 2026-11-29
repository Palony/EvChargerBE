package com.wos.evcharger.dto;

public record ChargerDto(
        Long id,
        String code,
        String name,
        String location,
        Integer powerKw
) {
}
