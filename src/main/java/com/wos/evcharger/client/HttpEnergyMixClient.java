package com.wos.evcharger.client;

import com.wos.evcharger.dto.EnergyMixDto;
import com.wos.evcharger.dto.IntervalDto;
import com.wos.evcharger.exception.ExternalApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.DefaultUriBuilderFactory;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
public class HttpEnergyMixClient implements EnergyMixClient {

    private static final DateTimeFormatter API_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm'Z'");

    private final RestClient restClient;

    public HttpEnergyMixClient(RestClient.Builder builder, @Value("${api.url}") String apiUrl) {
        // API nie akceptuje ":" zakodowanego jako %3A – kodujemy tylko znaki niedozwolone w ścieżce
        DefaultUriBuilderFactory uriFactory = new DefaultUriBuilderFactory(apiUrl);
        uriFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.URI_COMPONENT);

        this.restClient = builder
                .uriBuilderFactory(uriFactory)
                .build();
    }

    @Override
    public List<IntervalDto> getGeneration(OffsetDateTime from, OffsetDateTime to) {
        EnergyMixDto energyMixDto;
        try {
            energyMixDto = restClient.get()
                    .uri("/{from}/{to}", toApiFormat(from), toApiFormat(to))
                    .retrieve()
                    .body(EnergyMixDto.class);
        } catch (RestClientException e) {
            throw new ExternalApiException("Api connection failed: " + e.getMessage());
        }

        if (energyMixDto == null || energyMixDto.getData() == null) {
            throw new ExternalApiException("Api returned empty response");
        }
        return energyMixDto.getData();
    }

    private static String toApiFormat(OffsetDateTime dateTime) {
        return dateTime.withOffsetSameInstant(ZoneOffset.UTC).format(API_FORMAT);
    }
}
