package com.mopo.buzz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.service.GeminiService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class BuzzClassifierTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final BuzzClassifier.MovieContext ctx =
            new BuzzClassifier.MovieContext("Test Movie", "Hero", "Director");

    @Test
    void parsesStructuredJsonAndNeutralizesFanWarAndLowConfidence() {
        GeminiService gemini = mock(GeminiService.class);
        when(gemini.isConfigured()).thenReturn(true);
        when(gemini.sendMessage(anyString(), anyString())).thenReturn(Optional.of("""
                ```json
                [
                 {"i":0,"sentiment":"positive","intensity":0.9,"aspects":["music_bgm","bogus"],
                  "intent":"repeat","sarcasm":false,"fan_war":false,"spoiler":false,"abuse":false,
                  "relevance":"relevant","language":"roman_telugu","confidence":0.92},
                 {"i":1,"sentiment":"positive","intensity":0.8,"aspects":["hero"],
                  "intent":"none","sarcasm":false,"fan_war":true,"spoiler":false,"abuse":false,
                  "relevance":"relevant","language":"roman_telugu","confidence":0.9},
                 {"i":2,"sentiment":"negative","intensity":0.5,"aspects":[],
                  "intent":"none","sarcasm":true,"fan_war":false,"spoiler":true,"abuse":false,
                  "relevance":"relevant","language":"english","confidence":0.2}
                ]
                ```"""));
        BuzzClassifier classifier = new BuzzClassifier(gemini, mapper, 20);
        var out = classifier.classify(List.of(
                new BuzzClassifier.CommentInput(1L, "BGM goosebumps ra"),
                new BuzzClassifier.CommentInput(2L, "mee hero ki acting radu"),
                new BuzzClassifier.CommentInput(3L, "climax twist...")), ctx);

        assertEquals(3, out.size());
        assertEquals("positive", out.get(0).sentiment());
        assertEquals(List.of("music_bgm"), out.get(0).aspects()); // bogus aspect dropped
        assertEquals("GEMINI", out.get(0).classifierKind());
        assertEquals("neutral", out.get(1).sentiment()); // fan-war praise != movie sentiment
        assertTrue(out.get(1).fanWar());
        assertEquals("uncertain", out.get(2).sentiment()); // low confidence
        assertTrue(out.get(2).spoiler());
    }

    @Test
    void heuristicFallbackRoutesButNeverVerdicts() {
        GeminiService gemini = mock(GeminiService.class);
        when(gemini.isConfigured()).thenReturn(false);
        BuzzClassifier classifier = new BuzzClassifier(gemini, mapper, 20);
        var out = classifier.classify(List.of(
                new BuzzClassifier.CommentInput(1L, "BGM chala bagundi ra, climax twist super"),
                new BuzzClassifier.CommentInput(2L, "ticket price ekkuva, OTT lo chusta")), ctx);

        assertEquals("uncertain", out.get(0).sentiment());
        assertEquals("HEURISTIC", out.get(0).classifierKind());
        assertTrue(out.get(0).aspects().contains("music_bgm"));
        assertTrue(out.get(0).spoiler());
        assertEquals("roman_telugu", out.get(0).language());
        assertEquals("wait_ott", out.get(1).intent());
        assertTrue(out.get(1).aspects().contains("pricing"));
    }

    @Test
    void requestCapFallsBackToHeuristic() {
        GeminiService gemini = mock(GeminiService.class);
        when(gemini.isConfigured()).thenReturn(true);
        BuzzClassifier classifier = new BuzzClassifier(gemini, mapper, 0);
        var out = classifier.classify(
                List.of(new BuzzClassifier.CommentInput(1L, "super movie")), ctx);
        assertEquals("HEURISTIC", out.get(0).classifierKind());
        verify(gemini, never()).sendMessage(anyString(), anyString());
    }

    @Test
    void unparseableGeminiResponseFallsBack() {
        GeminiService gemini = mock(GeminiService.class);
        when(gemini.isConfigured()).thenReturn(true);
        when(gemini.sendMessage(anyString(), anyString()))
                .thenReturn(Optional.of("sorry, I cannot classify these"));
        BuzzClassifier classifier = new BuzzClassifier(gemini, mapper, 20);
        var out = classifier.classify(
                List.of(new BuzzClassifier.CommentInput(1L, "super movie")), ctx);
        assertEquals("HEURISTIC", out.get(0).classifierKind());
        assertEquals("uncertain", out.get(0).sentiment());
    }
}
