package com.wos.evcharger.dto;

import lombok.Data;

import java.util.List;

@Data
public class EnergyMixDto {
    List<IntervalDto> data;
}