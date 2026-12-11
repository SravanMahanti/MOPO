package com.mopo.buzz;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Is this video actually about THIS movie?" gate, run before any comment
 * quota is spent. Main pollution sources (research): same-title old films
 * and the hero's other movies. Decisions:
 *   ACCEPT — title phrase (or all significant title tokens) present;
 *   REVIEW — partial title match, or title match but a different release
 *            year is named (same-title pollution suspect);
 *   REJECT — no meaningful title match (hero-only hits land here: a hero
 *            name alone is his whole filmography, not this movie).
 * REVIEW videos are stored but not sampled until a human promotes them.
 */
@Component
public class RelevanceGate {

    public enum Status {ACCEPT, REVIEW, REJECT}

    public record Decision(Status status, double score, String reason) {
    }

    private static final Set<String> STOP = Set.of(
            "the", "a", "an", "movie", "film", "official", "trailer", "teaser",
            "song", "video", "hd", "4k", "telugu", "new", "full");
    private static final Pattern YEAR = Pattern.compile("\\b(19\\d{2}|20\\d{2})\\b");

    public Decision evaluate(String videoTitle, String description, String channelTitle,
                             BuzzTrackedMovie movie) {
        String hayTitle = normalize(videoTitle);
        String hayAll = hayTitle + " " + normalize(description) + " " + normalize(channelTitle);
        String titleNorm = normalize(movie.getTitleEn());
        Set<String> titleTokens = significantTokens(titleNorm);
        if (titleTokens.isEmpty()) {
            return new Decision(Status.REJECT, 0.0, "tracked movie has no usable title");
        }

        boolean phraseInTitle = !titleNorm.isBlank() && hayTitle.contains(titleNorm);
        boolean phraseAnywhere = !titleNorm.isBlank() && hayAll.contains(titleNorm);
        Set<String> hayTokens = new HashSet<>(Set.of(hayAll.split(" ")));
        long matched = titleTokens.stream().filter(hayTokens::contains).count();
        double tokenRatio = (double) matched / titleTokens.size();

        boolean heroPresent = movie.getHeroName() != null
                && !normalize(movie.getHeroName()).isBlank()
                && hayAll.contains(normalize(movie.getHeroName()));

        // Same-title pollution: a year is named and it is not our release year.
        Integer releaseYear = movie.getReleaseDate() == null ? null : movie.getReleaseDate().getYear();
        boolean yearMismatch = false;
        boolean yearMatch = false;
        Matcher m = YEAR.matcher(hayAll);
        while (m.find()) {
            int y = Integer.parseInt(m.group(1));
            if (releaseYear != null && y == releaseYear) yearMatch = true;
            if (releaseYear != null && Math.abs(y - releaseYear) >= 2) yearMismatch = true;
        }

        double score = (phraseInTitle ? 0.7 : phraseAnywhere ? 0.5 : tokenRatio * 0.5)
                + (heroPresent ? 0.2 : 0.0) + (yearMatch ? 0.1 : 0.0);

        if ((phraseAnywhere || tokenRatio == 1.0) && yearMismatch && !yearMatch && !heroPresent) {
            return new Decision(Status.REVIEW, Math.min(score, 0.6),
                    "title matches but a different year is named (same-title pollution suspect)");
        }
        if (phraseInTitle || tokenRatio == 1.0) {
            return new Decision(Status.ACCEPT, Math.min(1.0, Math.max(score, 0.7)),
                    phraseInTitle ? "title phrase in video title" : "all title tokens present");
        }
        if (tokenRatio >= 0.5 && titleTokens.size() > 1) {
            return new Decision(Status.REVIEW, score,
                    "partial title match (" + matched + "/" + titleTokens.size() + " tokens)");
        }
        return new Decision(Status.REJECT, score,
                heroPresent ? "hero mentioned but title absent (hero filmography pollution)"
                        : "title not present");
    }

    static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\u0C00-\\u0C7F ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return n;
    }

    static Set<String> significantTokens(String normalized) {
        Set<String> out = new HashSet<>();
        for (String t : normalized.split(" ")) {
            if (t.length() >= 3 && !STOP.contains(t)) out.add(t);
        }
        return out;
    }
}
