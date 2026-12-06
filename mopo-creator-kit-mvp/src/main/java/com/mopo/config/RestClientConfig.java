package com.mopo.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class RestClientConfig {

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(10))
                .setReadTimeout(Duration.ofSeconds(15))
                .build();
    }

    /**
     * Dedicated RestTemplate for Gemini AI calls. AI generation (e.g. a Mood
     * Journey JSON with 3-5 films) routinely takes longer than the shared
     * 15 s read timeout, which made Gemini calls fail with a read timeout
     * and forced every long AI feature onto the heuristic fallback. 60 s
     * gives the model room to finish without affecting the fast TMDB calls
     * that share the default bean.
     */
    @Bean
    public RestTemplate geminiRestTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(Duration.ofSeconds(10))
                .setReadTimeout(Duration.ofSeconds(60))
                .build();
    }
}
