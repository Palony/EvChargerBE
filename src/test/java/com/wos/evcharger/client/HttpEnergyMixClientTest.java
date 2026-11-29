package com.wos.evcharger.client;

import com.wos.evcharger.dto.IntervalDto;
import com.wos.evcharger.exception.ExternalApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpEnergyMixClientTest {

    private static final String BASE_URL = "https://api.test/generation";

    private MockRestServiceServer server;
    private HttpEnergyMixClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HttpEnergyMixClient(builder, BASE_URL);
    }

    // RestClient koduje ":" w zmiennych URI jako %3A – API to dekoduje
    @Test
    void sendsDatesConvertedToUtc() {
        server.expect(requestTo(BASE_URL + "/2026-06-14T23%3A00Z/2026-06-17T23%3A00Z"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"data\":[]}", MediaType.APPLICATION_JSON));

        client.getGeneration(
                OffsetDateTime.parse("2026-06-15T00:00+01:00"),
                OffsetDateTime.parse("2026-06-18T00:00+01:00"));

        server.verify();
    }

    @Test
    void parsesApiResponse() {
        String json = """
                {"data":[
                  {"from":"2026-01-15T00:00Z","to":"2026-01-15T00:30Z",
                   "generationmix":[{"fuel":"wind","perc":42.5},{"fuel":"gas","perc":57.5}]}
                ]}
                """;
        server.expect(requestTo(BASE_URL + "/2026-01-15T00%3A00Z/2026-01-16T00%3A00Z"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        List<IntervalDto> result = client.getGeneration(
                OffsetDateTime.parse("2026-01-15T00:00Z"),
                OffsetDateTime.parse("2026-01-16T00:00Z"));

        assertThat(result).hasSize(1);
        IntervalDto interval = result.get(0);
        assertThat(interval.getFrom().toInstant()).isEqualTo(Instant.parse("2026-01-15T00:00:00Z"));
        assertThat(interval.getTo().toInstant()).isEqualTo(Instant.parse("2026-01-15T00:30:00Z"));
        assertThat(interval.getGenerationmix())
                .extracting(g -> g.getFuel(), g -> g.getPerc())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("wind", 42.5f),
                        org.assertj.core.groups.Tuple.tuple("gas", 57.5f));
    }

    @Test
    void serverError_throwsExternalApiException() {
        server.expect(requestTo(BASE_URL + "/2026-01-15T00%3A00Z/2026-01-16T00%3A00Z"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.getGeneration(
                OffsetDateTime.parse("2026-01-15T00:00Z"),
                OffsetDateTime.parse("2026-01-16T00:00Z")))
                .isInstanceOf(ExternalApiException.class);
    }

    @Test
    void responseWithoutData_throwsExternalApiException() {
        server.expect(requestTo(BASE_URL + "/2026-01-15T00%3A00Z/2026-01-16T00%3A00Z"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.getGeneration(
                OffsetDateTime.parse("2026-01-15T00:00Z"),
                OffsetDateTime.parse("2026-01-16T00:00Z")))
                .isInstanceOf(ExternalApiException.class)
                .hasMessageContaining("empty");
    }
}
