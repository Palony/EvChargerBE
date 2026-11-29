package com.wos.evcharger.service;

import com.wos.evcharger.dto.ChargerDto;
import com.wos.evcharger.entity.Charger;
import com.wos.evcharger.repository.ChargerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChargerServiceTest {

    private final ChargerRepository repository = mock(ChargerRepository.class);
    private final ChargerService service = new ChargerService(repository);

    @Test
    void returnsChargersSortedByCodeMappedToDto() {
        Charger charger = new Charger();
        charger.setId(1L);
        charger.setCode("LDN-01");
        charger.setName("King's Cross Rapid");
        charger.setLocation("London");
        charger.setPowerKw(150);
        when(repository.findAll(Sort.by("code"))).thenReturn(List.of(charger));

        assertThat(service.getAllChargers()).containsExactly(
                new ChargerDto(1L, "LDN-01", "King's Cross Rapid", "London", 150));
    }

    @Test
    void noChargers_returnsEmptyList() {
        when(repository.findAll(Sort.by("code"))).thenReturn(List.of());

        assertThat(service.getAllChargers()).isEmpty();
    }
}
