package com.mopo.buzz;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stratified comment sampling (research: never classify everything; split
 * relevance-ordered = what audiences see and time-ordered = what's happening
 * now, capped per video). Exact-hash dedupe before classifying: fan
 * copy-paste slogans can be 20–40% of volume — counted once for sentiment,
 * reported separately as the duplication rate (coordinated-looking signal).
 * Near-duplicate collapse via pgvector embeddings is a later step; the
 * guarded embedding column exists in V48 for it.
 */
@Component
public class CommentSampler {

    public record RawComment(String youtubeCommentId, Long sourceVideoId, String authorDisplayName,
                             String text, Long likeCount, LocalDateTime publishedAt, String sampleOrder) {
    }

    public record SampleResult(List<RawComment> kept, int totalSeen, int duplicatesRemoved,
                               double duplicationRate) {
    }

    /**
     * @param perVideoCap max kept comments per (video, order) stratum
     * @param totalCap    max kept comments overall (round-robin across strata
     *                    so one viral video cannot eat the whole sample)
     */
    public SampleResult sample(List<RawComment> raw, int perVideoCap, int totalCap) {
        if (raw == null || raw.isEmpty()) return new SampleResult(List.of(), 0, 0, 0.0);

        // 1) Exact dedupe on normalized text hash (first occurrence wins,
        //    preferring the higher-like copy so kept rows are the visible ones).
        List<RawComment> sorted = new ArrayList<>(raw);
        sorted.sort(Comparator.comparingLong((RawComment c) -> c.likeCount() == null ? 0 : c.likeCount()).reversed());
        Set<String> seenIds = new HashSet<>();
        Set<String> seenHashes = new HashSet<>();
        List<RawComment> deduped = new ArrayList<>();
        int duplicates = 0;
        for (RawComment c : sorted) {
            if (c.youtubeCommentId() != null && !seenIds.add(c.youtubeCommentId())) {
                duplicates++;
                continue;
            }
            if (!seenHashes.add(textHash(c.text()))) {
                duplicates++;
                continue;
            }
            deduped.add(c);
        }

        // 2) Stratify by (video, order), cap per stratum, round-robin to totalCap.
        Map<String, List<RawComment>> strata = new LinkedHashMap<>();
        for (RawComment c : deduped) {
            String key = c.sourceVideoId() + "|" + (c.sampleOrder() == null ? "relevance" : c.sampleOrder());
            List<RawComment> bucket = strata.computeIfAbsent(key, k -> new ArrayList<>());
            if (bucket.size() < Math.max(1, perVideoCap)) bucket.add(c);
        }
        List<RawComment> kept = new ArrayList<>();
        boolean progressed = true;
        Map<String, Integer> cursor = new HashMap<>();
        while (kept.size() < totalCap && progressed) {
            progressed = false;
            for (Map.Entry<String, List<RawComment>> e : strata.entrySet()) {
                if (kept.size() >= totalCap) break;
                int i = cursor.getOrDefault(e.getKey(), 0);
                if (i < e.getValue().size()) {
                    kept.add(e.getValue().get(i));
                    cursor.put(e.getKey(), i + 1);
                    progressed = true;
                }
            }
        }
        double dupRate = raw.isEmpty() ? 0.0 : (double) duplicates / raw.size();
        return new SampleResult(kept, raw.size(), duplicates, dupRate);
    }

    /** SHA-256 of normalized text — stable across runs for dedupe/lineage. */
    public static String textHash(String text) {
        String norm = text == null ? "" : text.toLowerCase()
                .replaceAll("\\s+", " ").trim();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(norm.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(norm.hashCode());
        }
    }
}
