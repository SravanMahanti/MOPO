package com.mopo.buzz;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommentSamplerTest {

    private final CommentSampler sampler = new CommentSampler();

    private CommentSampler.RawComment c(String id, Long video, String text, long likes, String order) {
        return new CommentSampler.RawComment(id, video, "fan", text, likes, null, order);
    }

    @Test
    void exactDedupeCountsDuplicationRate() {
        List<CommentSampler.RawComment> raw = List.of(
                c("1", 1L, "Jai Hero! Blockbuster!", 100, "relevance"),
                c("2", 1L, "jai hero! blockbuster!", 5, "time"),
                c("3", 1L, "JAI HERO! BLOCKBUSTER!", 3, "time"),
                c("4", 1L, "BGM superb", 50, "relevance"),
                c("1", 1L, "duplicate id row", 1, "time"));
        var result = sampler.sample(raw, 100, 100);
        assertEquals(5, result.totalSeen());
        assertEquals(3, result.duplicatesRemoved());
        assertEquals(2, result.kept().size());
        assertEquals(0.6, result.duplicationRate(), 1e-9);
        // highest-like copy of the slogan is the one kept
        assertTrue(result.kept().stream().anyMatch(k -> k.youtubeCommentId().equals("1")));
    }

    @Test
    void stratifiedCapsRoundRobinAcrossVideos() {
        List<CommentSampler.RawComment> raw = new ArrayList<>();
        for (int i = 0; i < 50; i++) raw.add(c("a" + i, 1L, "video one comment " + i, 100 - i, "relevance"));
        for (int i = 0; i < 50; i++) raw.add(c("b" + i, 2L, "video two comment " + i, 100 - i, "relevance"));
        var result = sampler.sample(raw, 10, 12);
        assertEquals(12, result.kept().size());
        long fromVideo2 = result.kept().stream().filter(k -> k.sourceVideoId() == 2L).count();
        assertEquals(6, fromVideo2); // viral video cannot eat the whole sample
    }

    @Test
    void emptyInputIsHonestEmpty() {
        var result = sampler.sample(List.of(), 10, 10);
        assertEquals(0, result.kept().size());
        assertEquals(0.0, result.duplicationRate());
    }

    @Test
    void textHashStableAndNormalizationInsensitive() {
        assertEquals(CommentSampler.textHash("Super  Movie"), CommentSampler.textHash("super movie"));
        assertNotEquals(CommentSampler.textHash("super movie"), CommentSampler.textHash("flop movie"));
        assertEquals(64, CommentSampler.textHash("x").length());
    }
}
