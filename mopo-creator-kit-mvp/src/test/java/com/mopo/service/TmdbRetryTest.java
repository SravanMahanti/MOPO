package com.mopo.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Unit tests for {@link TmdbClient} retry behaviour, using a mocked HTTP
 * server — no live TMDB calls.
 */
class TmdbRetryTest {

    private static final String URL = "https://api.themoviedb.org/3/movie/changes?start_date=2026-11-16&end_date=2026-11-30&page=1";

    private RestTemplate restTemplate;
    private MockRestServiceServer server;
    private List<Long> sleeps;
    private TmdbClient client;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        sleeps = new ArrayList<>();
        client = new TmdbClient(restTemplate, sleeps::add);
    }

    @Test
    void retryOn429HonouringRetryAfterSeconds() {
        HttpHeaders retryAfter = new HttpHeaders();
        retryAfter.set(HttpHeaders.RETRY_AFTER, "2");
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(retryAfter));
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));

        String result = client.get(URL, String.class);

        assertEquals("{\"ok\":true}", result);
        assertEquals(List.of(2000L), sleeps, "Retry-After: 2 must be honoured as a 2000 ms delay");
        server.verify();
    }

    @Test
    void retryOn429HonouringRetryAfterHttpDate() {
        String httpDate = DateTimeFormatter.RFC_1123_DATE_TIME
                .format(ZonedDateTime.now(ZoneOffset.UTC).plusSeconds(5));
        HttpHeaders retryAfter = new HttpHeaders();
        retryAfter.set(HttpHeaders.RETRY_AFTER, httpDate);
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(retryAfter));
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));

        client.get(URL, String.class);

        assertEquals(1, sleeps.size());
        assertTrue(sleeps.get(0) >= 4000 && sleeps.get(0) <= 5000,
                "HTTP-date Retry-After ~5 s ahead must sleep ~5000 ms, was " + sleeps.get(0));
        server.verify();
    }

    @Test
    void retryOn5xxThenSucceedsWithBackoff() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));

        String result = client.get(URL, String.class);

        assertEquals("{\"ok\":true}", result);
        assertEquals(List.of(500L), sleeps, "First retry uses the 500 ms base backoff");
        server.verify();
    }

    @Test
    void givesUpAfterMaxAttemptsOn5xx() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThrows(HttpServerErrorException.class, () -> client.get(URL, String.class));

        assertEquals(List.of(500L, 1000L), sleeps, "Exponential backoff: 500 ms then 1000 ms");
        server.verify();
    }

    @Test
    void noRetryOn400() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThrows(HttpClientErrorException.class, () -> client.get(URL, String.class));

        assertTrue(sleeps.isEmpty(), "A 400 must not be retried");
        server.verify();
    }
}
