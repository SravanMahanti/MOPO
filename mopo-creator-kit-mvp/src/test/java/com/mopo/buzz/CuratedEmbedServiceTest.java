package com.mopo.buzz;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CuratedEmbedServiceTest {

    @Test
    void acceptsXAndTwitterStatusUrls() {
        var x = CuratedEmbedService.parseStatusUrl("https://x.com/TeluguFilm/status/1234567890");
        assertTrue(x.isPresent());
        assertEquals("1234567890", x.get().statusId());
        assertEquals("https://x.com/TeluguFilm/status/1234567890", x.get().canonicalUrl());

        var tw = CuratedEmbedService.parseStatusUrl(
                "https://twitter.com/hero_official/status/987654321?s=20&t=abc");
        assertTrue(tw.isPresent());
        assertEquals("https://x.com/hero_official/status/987654321", tw.get().canonicalUrl());

        assertTrue(CuratedEmbedService.parseStatusUrl(
                "https://www.x.com/a_b1/status/42/photo/1").isPresent());
    }

    @Test
    void rejectsEverythingElse() {
        // pasted embed HTML / script (XSS hole), lookalike hosts, non-status paths, http
        assertTrue(CuratedEmbedService.parseStatusUrl("<blockquote class=\"twitter-tweet\">").isEmpty());
        assertTrue(CuratedEmbedService.parseStatusUrl("https://x.com.evil.com/a/status/123").isEmpty());
        assertTrue(CuratedEmbedService.parseStatusUrl("https://evilx.com/a/status/123").isEmpty());
        assertTrue(CuratedEmbedService.parseStatusUrl("https://x.com/a/profile").isEmpty());
        assertTrue(CuratedEmbedService.parseStatusUrl("https://x.com/a/status/abc").isEmpty());
        assertTrue(CuratedEmbedService.parseStatusUrl("http://x.com/a/status/123").isEmpty());
        assertTrue(CuratedEmbedService.parseStatusUrl("https://instagram.com/p/ABC123/").isEmpty());
        assertTrue(CuratedEmbedService.parseStatusUrl(null).isEmpty());
        assertTrue(CuratedEmbedService.parseStatusUrl("").isEmpty());
    }
}
