package com.wos.evcharger.dto;

import lombok.Data;

import java.time.OffsetDateTime;

@Data
public class OptimalWindowDto {
    private OffsetDateTime from;
    private OffsetDateTime to;
    private double cleanEnergy;
}