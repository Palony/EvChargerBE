package com.wos.evcharger.client;

import com.wos.evcharger.dto.IntervalDto;

import java.time.OffsetDateTime;
import java.util.List;

public interface EnergyMixClient {

    List<IntervalDto> getGeneration(OffsetDateTime from, OffsetDateTime to);

}
