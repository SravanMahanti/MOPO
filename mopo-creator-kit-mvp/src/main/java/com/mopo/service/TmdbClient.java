package com.mopo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Thin TMDB HTTP client with retries.
 *
 * <p>Wraps the shared timeout-configured {@link RestTemplate} bean (10 s
 * connect / 15 s read) and adds what it lacks: retry with exponential
 * backoff (max {@link #MAX_ATTEMPTS} attempts) on 5xx and on 429, honouring
 * {@code Retry-After} (seconds or HTTP-date) on 429, and no retry on any
 * other 4xx. Transport failures (timeouts, connection errors) are retried
 * like 5xx. All retries are logged; the last failure is rethrown to the
 * caller.</p>
 */
public class TmdbClient {

    private static final Logger logger = LoggerFactory.getLogger(TmdbClient.class);

    /** Maximum total attempts per request (1 initial + 2 retries). */
    public static final int MAX_ATTEMPTS = 3;

    private static final long BASE_BACKOFF_MILLIS = 500;

    /** Test seam: sleeps between retries (production: {@link Thread#sleep(long)}). */
    public interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private final RestTemplate restTemplate;
    private final Sleeper sleeper;

    public TmdbClient(RestTemplate restTemplate) {
        this(restTemplate, millis -> {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Retry sleep interrupted", e);
            }
        });
    }

    TmdbClient(RestTemplate restTemplate, Sleeper sleeper) {
        this.restTemplate = restTemplate;
        this.sleeper = sleeper;
    }

    /** GET {@code url} with retries; throws the last failure after {@link #MAX_ATTEMPTS} attempts. */
    public <T> T get(String url, Class<T> responseType) {
        int attempt = 0;
        while (true) {
            attempt++;
            try {
                return restTemplate.getForObject(url, responseType);
            } catch (HttpStatusCodeException e) {
                int status = e.getStatusCode().value();
                if (attempt >= MAX_ATTEMPTS || !isRetryable(status)) {
                    throw e;
                }
                sleepBeforeRetry(attempt, url, status, e.getResponseHeaders());
            } catch (ResourceAccessException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw e;
                }
                logger.debug("TMDB request failed (attempt {}/{}): {} — retrying", attempt, MAX_ATTEMPTS, e.getMessage());
                sleep(backoffMillis(attempt, null));
            }
        }
    }

    private boolean isRetryable(int status) {
        return status == 429 || (status >= 500 && status <= 599);
    }

    private void sleepBeforeRetry(int attempt, String url, int status, HttpHeaders headers) {
        long delay = retryDelayMillis(attempt, headers);
        logger.debug("TMDB request to {} failed with {} (attempt {}/{}); retrying in {} ms",
                url, status, attempt, MAX_ATTEMPTS, delay);
        sleep(delay);
    }

    private void sleep(long millis) {
        try {
            sleeper.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Retry sleep interrupted", e);
        }
    }

    private long backoffMillis(int attempt, HttpHeaders headers) {
        return BASE_BACKOFF_MILLIS * (1L << (attempt - 1));
    }

    /**
     * Delay before the next retry: {@code Retry-After} (seconds, or an
     * HTTP-date) when present, otherwise exponential backoff from
     * {@link #BASE_BACKOFF_MILLIS}.
     */
    long retryDelayMillis(int attempt, HttpHeaders headers) {
        if (headers != null) {
            String retryAfter = headers.getFirst(HttpHeaders.RETRY_AFTER);
            if (retryAfter != null && !retryAfter.isBlank()) {
                String value = retryAfter.trim();
                try {
                    return Long.parseLong(value) * 1000L;
                } catch (NumberFormatException ignored) {
                    // Not seconds — try an HTTP-date.
                }
                try {
                    ZonedDateTime until = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME);
                    return Math.max(0, until.toInstant().toEpochMilli() - System.currentTimeMillis());
                } catch (DateTimeParseException ignored) {
                    logger.debug("Unparseable Retry-After header '{}'; using backoff", value);
                }
            }
        }
        return backoffMillis(attempt, headers);
    }
}
