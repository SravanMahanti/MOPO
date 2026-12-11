package com.mopo.buzz;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds the studio-confirmed query pack for a tracked movie (research:
 * title EN + Telugu script, title+trailer/teaser/song/review/"public talk"/
 * interview, hero+title, misspellings, hashtags). Pure function of the
 * tracked-movie fields so it is unit-testable and the pack can be shown to
 * the studio for confirmation before any quota is spent.
 */
@Component
public class QueryPackBuilder {

    public record QuerySpec(String queryText, String queryKind) {
    }

    public List<QuerySpec> build(BuzzTrackedMovie movie) {
        return build(movie.getTitleEn(), movie.getTitleTe(), movie.getHeroName(),
                movie.getHashtagsCsv(), movie.getMisspellingsCsv());
    }

    public List<QuerySpec> build(String titleEn, String titleTe, String heroName,
                                 String hashtagsCsv, String misspellingsCsv) {
        List<QuerySpec> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        String title = trim(titleEn);
        if (title == null) return out;

        add(out, seen, title + " trailer", "TRAILER");
        add(out, seen, title + " teaser", "TEASER");
        add(out, seen, title + " song", "SONG");
        add(out, seen, title + " review", "REVIEW");
        add(out, seen, title + " public talk", "PUBLIC_TALK");
        add(out, seen, title + " interview", "INTERVIEW");
        add(out, seen, title + " movie", "TITLE");
        if (trim(titleTe) != null) {
            add(out, seen, titleTe.trim(), "TITLE_TE");
            add(out, seen, titleTe.trim() + " trailer", "TRAILER_TE");
        }
        if (trim(heroName) != null) {
            add(out, seen, heroName.trim() + " " + title, "HERO_TITLE");
        }
        for (String tag : splitCsv(hashtagsCsv)) {
            add(out, seen, tag.startsWith("#") ? tag : "#" + tag, "HASHTAG");
        }
        for (String miss : splitCsv(misspellingsCsv)) {
            add(out, seen, miss + " trailer", "MISSPELLING");
        }
        return out;
    }

    private void add(List<QuerySpec> out, Set<String> seen, String q, String kind) {
        String norm = q.trim().replaceAll("\\s+", " ");
        if (!norm.isEmpty() && seen.add(norm.toLowerCase())) {
            out.add(new QuerySpec(norm, kind));
        }
    }

    static List<String> splitCsv(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null) return out;
        for (String part : csv.split(",")) {
            String p = part.trim();
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    private static String trim(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
