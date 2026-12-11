package com.mopo.buzz;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Curated X embeds v1 (research): producer/admin pastes a public post URL,
 * server validates x.com/twitter.com /status/&lt;id&gt; ONLY (never pasted
 * embed HTML — XSS hole), fetches free oEmbed (omit_script + dnt, one
 * widgets.js per page on the frontend), stores html/author/url, labels it
 * "Producer picks" — curated praise is not neutral buzz measurement.
 * Revalidation marks deleted/protected posts DEAD; dead embeds are dropped,
 * never preserved via screenshots.
 */
@Service
public class CuratedEmbedService {

    private static final Logger log = LoggerFactory.getLogger(CuratedEmbedService.class);
    public static final String LABEL = "Producer picks";

    private static final Pattern STATUS_URL = Pattern.compile(
            "^https://(?:www\\.|mobile\\.)?(?:x\\.com|twitter\\.com)/([A-Za-z0-9_]{1,15})/status/(\\d{1,25})(?:[/?#].*)?$");

    private final BuzzCuratedEmbedRepository embedRepo;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public CuratedEmbedService(BuzzCuratedEmbedRepository embedRepo, RestTemplate restTemplate,
                               ObjectMapper objectMapper) {
        this.embedRepo = embedRepo;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public record ParsedEmbed(String handle, String statusId, String canonicalUrl) {
    }

    /** Strict URL validation — the only accepted shape. */
    public static Optional<ParsedEmbed> parseStatusUrl(String url) {
        if (url == null) return Optional.empty();
        Matcher m = STATUS_URL.matcher(url.trim());
        if (!m.matches()) return Optional.empty();
        String handle = m.group(1);
        String statusId = m.group(2);
        return Optional.of(new ParsedEmbed(handle, statusId,
                "https://x.com/" + handle + "/status/" + statusId));
    }

    @Transactional
    public BuzzCuratedEmbed add(Long trackedMovieId, String url, Long addedByUserId) {
        ParsedEmbed parsed = parseStatusUrl(url)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Only public x.com/twitter.com /status/<id> URLs are accepted"));
        if (embedRepo.existsByTrackedMovieIdAndStatusId(trackedMovieId, parsed.statusId())) {
            throw new IllegalArgumentException("This post is already curated for the movie");
        }
        JsonNode oembed = fetchOEmbed(parsed.canonicalUrl());
        if (oembed == null) {
            throw new IllegalArgumentException(
                    "Post could not be embedded (deleted, protected, or oEmbed unavailable)");
        }
        BuzzCuratedEmbed embed = new BuzzCuratedEmbed();
        embed.setTrackedMovieId(trackedMovieId);
        embed.setPostUrl(parsed.canonicalUrl());
        embed.setStatusId(parsed.statusId());
        embed.setAuthorName(oembed.path("author_name").asText(null));
        embed.setAuthorUrl(oembed.path("author_url").asText(null));
        embed.setEmbedHtml(oembed.path("html").asText(null));
        embed.setLabel(LABEL);
        embed.setStatus("ACTIVE");
        embed.setAddedByUserId(addedByUserId);
        embed.setLastValidatedAt(LocalDateTime.now());
        return embedRepo.save(embed);
    }

    /** Re-check one embed; 404/403 from oEmbed means deleted/protected. */
    @Transactional
    public BuzzCuratedEmbed revalidate(BuzzCuratedEmbed embed) {
        JsonNode oembed = fetchOEmbed(embed.getPostUrl());
        embed.setLastValidatedAt(LocalDateTime.now());
        if (oembed == null) {
            embed.setStatus("DEAD");
            embed.setEmbedHtml(null); // never preserve a deleted post
        } else {
            embed.setStatus("ACTIVE");
            embed.setEmbedHtml(oembed.path("html").asText(embed.getEmbedHtml()));
            embed.setAuthorName(oembed.path("author_name").asText(embed.getAuthorName()));
        }
        return embedRepo.save(embed);
    }

    @Transactional
    public int revalidateAllActive() {
        int dead = 0;
        for (BuzzCuratedEmbed embed : embedRepo.findByStatus("ACTIVE")) {
            if ("DEAD".equals(revalidate(embed).getStatus())) dead++;
        }
        return dead;
    }

    private JsonNode fetchOEmbed(String postUrl) {
        String url = UriComponentsBuilder.fromHttpUrl("https://publish.x.com/oembed")
                .queryParam("url", postUrl)
                .queryParam("omit_script", "true")
                .queryParam("dnt", "true")
                .queryParam("theme", "dark")
                .build().toUriString();
        try {
            String body = restTemplate.getForObject(url, String.class);
            return body == null ? null : objectMapper.readTree(body);
        } catch (HttpClientErrorException e) {
            log.info("X oEmbed rejected {}: {}", postUrl, e.getStatusCode());
            return null;
        } catch (Exception e) {
            log.warn("X oEmbed fetch failed for {}: {}", postUrl, e.getMessage());
            return null;
        }
    }
}
