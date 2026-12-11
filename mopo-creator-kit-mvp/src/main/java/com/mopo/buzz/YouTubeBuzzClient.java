package com.mopo.buzz;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * YouTube Data API v3 client for buzz ingest: search.list (own 100/day
 * bucket), videos.list and commentThreads.list (1 unit each). Official API
 * only — no scraping, no yt-dlp, no quota evasion.
 *
 * <p>The API key comes from env {@code YOUTUBE_API_KEY} (property
 * {@code mopo.buzz.youtube.api-key}, default empty). With no key the client
 * is disabled and every method returns an empty list — callers surface an
 * honest disabled state, never mock data. application.properties is owned
 * by the parallel catalog build, so the property is documented here and in
 * the handoff report instead of being added there.</p>
 */
@Component
public class YouTubeBuzzClient {

    private static final Logger log = LoggerFactory.getLogger(YouTubeBuzzClient.class);
    private static final String BASE = "https://www.googleapis.com/youtube/v3";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final BuzzQuotaGuard quotaGuard;
    private final String apiKey;

    @Autowired
    public YouTubeBuzzClient(RestTemplate restTemplate, ObjectMapper objectMapper,
                             BuzzQuotaGuard quotaGuard,
                             @Value("${mopo.buzz.youtube.api-key:${YOUTUBE_API_KEY:}}") String apiKey) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.quotaGuard = quotaGuard;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public boolean isEnabled() {
        return !apiKey.isBlank();
    }

    public record VideoHit(String youtubeVideoId, String youtubeChannelId, String title,
                           String description, String channelTitle, LocalDateTime publishedAt) {
    }

    public record VideoStats(String youtubeVideoId, Long viewCount, Long likeCount, Long commentCount) {
    }

    public record CommentHit(String youtubeCommentId, String authorDisplayName, String text,
                             Long likeCount, LocalDateTime publishedAt) {
    }

    /** search.list — consumes 1 call from the 100/day search bucket. */
    public List<VideoHit> searchVideos(String query, int maxResults) {
        if (!isEnabled()) return List.of();
        if (!quotaGuard.tryAcquireSearch()) {
            log.warn("Buzz YouTube search cap reached; skipping query '{}'", query);
            return List.of();
        }
        String url = UriComponentsBuilder.fromHttpUrl(BASE + "/search")
                .queryParam("part", "snippet")
                .queryParam("type", "video")
                .queryParam("q", query)
                .queryParam("maxResults", Math.min(50, Math.max(1, maxResults)))
                .queryParam("regionCode", "IN")
                .queryParam("relevanceLanguage", "te")
                .queryParam("key", apiKey)
                .build().toUriString();
        JsonNode root = getJson(url, "search.list");
        List<VideoHit> out = new ArrayList<>();
        if (root == null) return out;
        for (JsonNode item : root.path("items")) {
            String videoId = item.path("id").path("videoId").asText(null);
            if (videoId == null) continue;
            JsonNode sn = item.path("snippet");
            out.add(new VideoHit(videoId, sn.path("channelId").asText(null),
                    sn.path("title").asText(null), sn.path("description").asText(null),
                    sn.path("channelTitle").asText(null), parseTime(sn.path("publishedAt").asText(null))));
        }
        return out;
    }

    /** videos.list statistics — 1 unit per call, up to 50 ids per call. */
    public List<VideoStats> videoStats(List<String> youtubeVideoIds) {
        if (!isEnabled() || youtubeVideoIds == null || youtubeVideoIds.isEmpty()) return List.of();
        List<VideoStats> out = new ArrayList<>();
        for (int i = 0; i < youtubeVideoIds.size(); i += 50) {
            List<String> batch = youtubeVideoIds.subList(i, Math.min(i + 50, youtubeVideoIds.size()));
            if (!quotaGuard.tryAcquireUnits(1)) break;
            String url = UriComponentsBuilder.fromHttpUrl(BASE + "/videos")
                    .queryParam("part", "statistics")
                    .queryParam("id", String.join(",", batch))
                    .queryParam("key", apiKey)
                    .build().toUriString();
            JsonNode root = getJson(url, "videos.list");
            if (root == null) continue;
            for (JsonNode item : root.path("items")) {
                JsonNode st = item.path("statistics");
                out.add(new VideoStats(item.path("id").asText(null),
                        asLong(st.path("viewCount")), asLong(st.path("likeCount")),
                        asLong(st.path("commentCount"))));
            }
        }
        return out;
    }

    /** commentThreads.list — 1 unit per page (up to 100 threads). */
    public List<CommentHit> commentThreads(String youtubeVideoId, String order, int maxResults) {
        if (!isEnabled()) return List.of();
        if (!quotaGuard.tryAcquireUnits(1)) return List.of();
        String url = UriComponentsBuilder.fromHttpUrl(BASE + "/commentThreads")
                .queryParam("part", "snippet")
                .queryParam("videoId", youtubeVideoId)
                .queryParam("order", "time".equals(order) ? "time" : "relevance")
                .queryParam("maxResults", Math.min(100, Math.max(1, maxResults)))
                .queryParam("textFormat", "plainText")
                .queryParam("key", apiKey)
                .build().toUriString();
        JsonNode root = getJson(url, "commentThreads.list");
        List<CommentHit> out = new ArrayList<>();
        if (root == null) return out;
        for (JsonNode item : root.path("items")) {
            JsonNode top = item.path("snippet").path("topLevelComment");
            JsonNode sn = top.path("snippet");
            String id = top.path("id").asText(null);
            if (id == null) continue;
            out.add(new CommentHit(id, sn.path("authorDisplayName").asText(null),
                    sn.path("textDisplay").asText(null),
                    sn.path("likeCount").isNumber() ? sn.path("likeCount").asLong() : null,
                    parseTime(sn.path("publishedAt").asText(null))));
        }
        return out;
    }

    private JsonNode getJson(String url, String method) {
        try {
            String body = restTemplate.getForObject(url, String.class);
            return body == null ? null : objectMapper.readTree(body);
        } catch (HttpClientErrorException e) {
            String resp = e.getResponseBodyAsString();
            if (e.getStatusCode() == HttpStatus.FORBIDDEN && resp != null && resp.contains("quotaExceeded")) {
                quotaGuard.markUpstreamExhausted();
                log.warn("YouTube quota exhausted upstream on {}; stopping buzz ingest until reset", method);
            } else {
                // Never log the URL: it carries the API key.
                log.warn("YouTube {} failed: {} {}", method, e.getStatusCode(), abbreviate(resp));
            }
            return null;
        } catch (Exception e) {
            log.warn("YouTube {} failed: {}", method, e.getMessage());
            return null;
        }
    }

    private static String abbreviate(String s) {
        if (s == null) return "";
        return s.length() > 200 ? s.substring(0, 200) : s;
    }

    private static Long asLong(JsonNode n) {
        if (n == null || n.isMissingNode() || n.isNull()) return null;
        try {
            return Long.parseLong(n.asText());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalDateTime parseTime(String iso) {
        if (iso == null || iso.isBlank()) return null;
        try {
            return LocalDateTime.ofInstant(Instant.parse(iso), ZoneOffset.UTC);
        } catch (Exception e) {
            return null;
        }
    }
}
