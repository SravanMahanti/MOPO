package com.mopo.buzz;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RelevanceGateTest {

    private final RelevanceGate gate = new RelevanceGate();

    private BuzzTrackedMovie movie() {
        BuzzTrackedMovie m = new BuzzTrackedMovie();
        m.setTitleEn("Devara Part 1");
        m.setHeroName("NTR");
        m.setReleaseDate(LocalDate.of(2024, 9, 27));
        return m;
    }

    @Test
    void acceptsTitlePhrase() {
        var d = gate.evaluate("Devara Part 1 Official Trailer | NTR", "watch now", "Label", movie());
        assertEquals(RelevanceGate.Status.ACCEPT, d.status());
    }

    @Test
    void rejectsHeroOnlyPollution() {
        var d = gate.evaluate("NTR best scenes compilation", "all movies", "FanChannel", movie());
        assertEquals(RelevanceGate.Status.REJECT, d.status());
    }

    @Test
    void sameTitleOldFilmGoesToReview() {
        BuzzTrackedMovie m = new BuzzTrackedMovie();
        m.setTitleEn("Pokiri");
        m.setHeroName("Mahesh Babu");
        m.setReleaseDate(LocalDate.of(2026, 1, 10));
        var d = gate.evaluate("Pokiri full movie 2006", "old classic", "OldChannel", m);
        assertEquals(RelevanceGate.Status.REVIEW, d.status());
    }

    @Test
    void partialTitleGoesToReview() {
        var d = gate.evaluate("Devara songs jukebox", "", "Label", movie());
        // "devara" matched, "part"/"1" missing -> partial
        assertEquals(RelevanceGate.Status.REVIEW, d.status());
    }

    @Test
    void queryPackCoversResearchKinds() {
        QueryPackBuilder builder = new QueryPackBuilder();
        List<QueryPackBuilder.QuerySpec> pack = builder.build(
                "Devara Part 1", "దేవర", "NTR", "#Devara,DevaraMovie", "Devra");
        var kinds = pack.stream().map(QueryPackBuilder.QuerySpec::queryKind).toList();
        assertTrue(kinds.containsAll(List.of("TRAILER", "TEASER", "SONG", "REVIEW",
                "PUBLIC_TALK", "INTERVIEW", "TITLE_TE", "HERO_TITLE", "HASHTAG", "MISSPELLING")));
        assertTrue(pack.stream().anyMatch(q -> q.queryText().equals("#DevaraMovie")));
    }
}
