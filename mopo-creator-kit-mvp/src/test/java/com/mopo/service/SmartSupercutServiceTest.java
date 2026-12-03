package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.config.AiTierConfig;
import com.mopo.config.ClaudeConfig;
import com.mopo.config.OpenAiConfig;
import com.mopo.entity.ClipSuggestion;
import com.mopo.repository.ClipSuggestionRepository;
import com.mopo.repository.PromotionRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class SmartSupercutServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parseAiSuggestions_validJsonArray() {
        SmartSupercutService service = createMinimalService();

        String json = """
                [
                  {
                    "start_time": 5,
                    "end_time": 20,
                    "title": "Opening Hook",
                    "description": "Strong opening dialogue grabs attention",
                    "transcript": "This is the moment",
                    "confidence": 0.92,
                    "clip_type": "DIALOGUE_PEAK"
                  },
                  {
                    "start_time": 45,
                    "end_time": 60,
                    "title": "Action Peak",
                    "description": "Intense scene cuts with high visual impact",
                    "transcript": "",
                    "confidence": 0.85,
                    "clip_type": "VISUAL_PEAK"
                  }
                ]
                """;

        List<ClipSuggestion> suggestions = service.parseAiSuggestions(
                "https://example.com/video.mp4", json, List.of());

        assertEquals(2, suggestions.size());
        assertEquals("Opening Hook", suggestions.get(0).getTitle());
        assertEquals(5, suggestions.get(0).getStartTimeSeconds());
        assertEquals(20, suggestions.get(0).getEndTimeSeconds());
        assertEquals("DIALOGUE_PEAK", suggestions.get(0).getClipType());
        assertEquals("Action Peak", suggestions.get(1).getTitle());
    }

    @Test
    void parseAiSuggestions_jsonWrappedInMarkdown() {
        SmartSupercutService service = createMinimalService();

        String json = """
                Here are my suggestions:
                [{"start_time":10,"end_time":25,"title":"Best Clip","description":"Great content","transcript":"","confidence":0.8,"clip_type":"VISUAL_PEAK"}]
                Some trailing text.
                """;

        List<ClipSuggestion> suggestions = service.parseAiSuggestions(
                "https://example.com/video.mp4", json, List.of());

        assertEquals(1, suggestions.size());
        assertEquals("Best Clip", suggestions.get(0).getTitle());
    }

    @Test
    void parseAiSuggestions_invalidJson_returnsEmpty() {
        SmartSupercutService service = createMinimalService();

        List<ClipSuggestion> suggestions = service.parseAiSuggestions(
                "https://example.com/video.mp4", "not json at all", List.of());

        assertTrue(suggestions.isEmpty());
    }

    @Test
    void buildFallbackSuggestions_shortVideo() {
        SmartSupercutService service = createMinimalService();

        List<ClipSuggestion> suggestions = service.buildFallbackSuggestions(
                "https://example.com/video.mp4", 10.0);

        assertEquals(1, suggestions.size());
        assertEquals("Opening Hook", suggestions.get(0).getTitle());
        assertEquals(0, suggestions.get(0).getStartTimeSeconds());
    }

    @Test
    void buildFallbackSuggestions_longVideo_generatesThree() {
        SmartSupercutService service = createMinimalService();

        List<ClipSuggestion> suggestions = service.buildFallbackSuggestions(
                "https://example.com/video.mp4", 120.0);

        assertEquals(3, suggestions.size());
        assertEquals("Opening Hook", suggestions.get(0).getTitle());
        assertEquals("Mid-Video Highlight", suggestions.get(1).getTitle());
        assertEquals("Climax Segment", suggestions.get(2).getTitle());
    }

    @Test
    void buildHeuristicSuggestions_fewScenes_returnsEmpty() {
        SmartSupercutService service = createMinimalService();

        List<ClipSuggestion> suggestions = service.buildHeuristicSuggestions(
                "https://example.com/video.mp4",
                List.of(new SceneDetectionService.SceneChange(5.0, 0.4)),
                List.of(),
                60.0);

        assertTrue(suggestions.isEmpty());
    }

    @Test
    void buildHeuristicSuggestions_withScenes_findsDensestRegion() {
        SmartSupercutService service = createMinimalService();

        List<SceneDetectionService.SceneChange> scenes = List.of(
                new SceneDetectionService.SceneChange(10.0, 0.5),
                new SceneDetectionService.SceneChange(12.0, 0.6),
                new SceneDetectionService.SceneChange(14.0, 0.7),
                new SceneDetectionService.SceneChange(50.0, 0.4),
                new SceneDetectionService.SceneChange(80.0, 0.3)
        );

        List<ClipSuggestion> suggestions = service.buildHeuristicSuggestions(
                "https://example.com/video.mp4", scenes, List.of(), 120.0);

        assertFalse(suggestions.isEmpty());
        assertEquals("Action Peak", suggestions.get(0).getTitle());
        assertTrue(suggestions.get(0).getStartTimeSeconds() <= 14);
    }

    @Test
    void buildHeuristicSuggestions_addsOpeningHook() {
        SmartSupercutService service = createMinimalService();

        List<SceneDetectionService.SceneChange> scenes = List.of(
                new SceneDetectionService.SceneChange(30.0, 0.5),
                new SceneDetectionService.SceneChange(35.0, 0.6),
                new SceneDetectionService.SceneChange(60.0, 0.4)
        );

        List<ClipSuggestion> suggestions = service.buildHeuristicSuggestions(
                "https://example.com/video.mp4", scenes, List.of(), 90.0);

        boolean hasHook = suggestions.stream()
                .anyMatch(s -> "Opening Hook".equals(s.getTitle()));
        assertTrue(hasHook, "Should include an Opening Hook when no suggestion covers the start");
    }

    @Test
    void buildHeuristicSuggestions_includesTranscript() {
        SmartSupercutService service = createMinimalService();

        List<SceneDetectionService.SceneChange> scenes = List.of(
                new SceneDetectionService.SceneChange(5.0, 0.5),
                new SceneDetectionService.SceneChange(8.0, 0.6)
        );
        List<WhisperService.TranscriptSegment> transcript = List.of(
                new WhisperService.TranscriptSegment(3.0, 10.0, "This is an important moment")
        );

        List<ClipSuggestion> suggestions = service.buildHeuristicSuggestions(
                "https://example.com/video.mp4", scenes, transcript, 60.0);

        boolean hasTranscript = suggestions.stream()
                .anyMatch(s -> s.getTranscript() != null && s.getTranscript().contains("important"));
        assertTrue(hasTranscript, "Heuristic suggestions should include overlapping transcript text");
    }

    @Test
    void clipSuggestion_durationCalculation() {
        ClipSuggestion clip = new ClipSuggestion(
                "url", 10, 25, "Test", "desc", "transcript", 0.8, "VISUAL_PEAK");
        assertEquals(15, clip.getDurationSeconds());
    }

    @Test
    void clipSuggestion_formattedTimeRange() {
        ClipSuggestion clip = new ClipSuggestion(
                "url", 65, 130, "Test", "desc", null, 0.8, "VISUAL_PEAK");
        assertEquals("1:05 - 2:10", clip.getFormattedTimeRange());
    }

    private SmartSupercutService createMinimalService() {
        OpenAiConfig openAiConfig = new OpenAiConfig();
        WhisperService whisperService = new WhisperService(openAiConfig, objectMapper);
        SceneDetectionService sceneDetectionService = new SceneDetectionService();
        AiProviderService aiProviderService = mock(AiProviderService.class);
        ClaudeConfig claudeConfig = new ClaudeConfig();
        SupercutService supercutService = new SupercutService(null, null, new LocalDiskSupercutStorage());

        return new SmartSupercutService(
                whisperService, sceneDetectionService, aiProviderService, claudeConfig,
                supercutService, null, null, objectMapper, new AiTierConfig(), mock(AiUsageMeteringService.class));
    }
}
