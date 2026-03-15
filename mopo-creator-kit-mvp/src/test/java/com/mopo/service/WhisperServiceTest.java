package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.config.OpenAiConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WhisperServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private WhisperService createService(boolean configured) {
        OpenAiConfig config = new OpenAiConfig();
        config.setEnabled(configured);
        config.setApiKey(configured ? "test-key" : "");
        return new WhisperService(config, objectMapper);
    }

    @Test
    void parseWhisperResponse_validSegments() throws Exception {
        WhisperService service = createService(false);

        String json = """
                {
                  "task": "transcribe",
                  "language": "english",
                  "duration": 45.5,
                  "text": "Hello world. This is a test.",
                  "segments": [
                    {"id": 0, "start": 0.0, "end": 2.5, "text": "Hello world."},
                    {"id": 1, "start": 3.0, "end": 5.8, "text": "This is a test."}
                  ]
                }
                """;

        List<WhisperService.TranscriptSegment> segments = service.parseWhisperResponse(json);

        assertEquals(2, segments.size());
        assertEquals("Hello world.", segments.get(0).text());
        assertEquals(0.0, segments.get(0).startTime());
        assertEquals(2.5, segments.get(0).endTime());
        assertEquals("This is a test.", segments.get(1).text());
        assertEquals(3.0, segments.get(1).startTime());
    }

    @Test
    void parseWhisperResponse_emptySegments() throws Exception {
        WhisperService service = createService(false);

        String json = """
                {"task":"transcribe","language":"english","duration":10.0,"text":"","segments":[]}
                """;

        List<WhisperService.TranscriptSegment> segments = service.parseWhisperResponse(json);
        assertTrue(segments.isEmpty());
    }

    @Test
    void parseWhisperResponse_skipsEmptyTextSegments() throws Exception {
        WhisperService service = createService(false);

        String json = """
                {
                  "segments": [
                    {"id": 0, "start": 0.0, "end": 1.0, "text": "Real text"},
                    {"id": 1, "start": 1.0, "end": 2.0, "text": ""},
                    {"id": 2, "start": 2.0, "end": 3.0, "text": "   "},
                    {"id": 3, "start": 3.0, "end": 4.0, "text": "More text"}
                  ]
                }
                """;

        List<WhisperService.TranscriptSegment> segments = service.parseWhisperResponse(json);

        assertEquals(2, segments.size());
        assertEquals("Real text", segments.get(0).text());
        assertEquals("More text", segments.get(1).text());
    }

    @Test
    void parseWhisperResponse_noSegmentsField() throws Exception {
        WhisperService service = createService(false);
        String json = """
                {"text": "Just plain text"}
                """;

        List<WhisperService.TranscriptSegment> segments = service.parseWhisperResponse(json);
        assertTrue(segments.isEmpty());
    }

    @Test
    void isAvailable_returnsFalse_whenNotConfigured() {
        WhisperService service = createService(false);
        assertFalse(service.isAvailable());
    }

    @Test
    void isAvailable_returnsTrue_whenConfigured() {
        WhisperService service = createService(true);
        assertTrue(service.isAvailable());
    }

    @Test
    void transcribe_returnsEmpty_whenNotConfigured() throws Exception {
        WhisperService service = createService(false);
        List<WhisperService.TranscriptSegment> result = service.transcribe("/fake/path.mp4");
        assertTrue(result.isEmpty());
    }

    @Test
    void transcriptSegment_recordValues() {
        WhisperService.TranscriptSegment seg = new WhisperService.TranscriptSegment(10.5, 15.3, "Test dialogue");
        assertEquals(10.5, seg.startTime());
        assertEquals(15.3, seg.endTime());
        assertEquals("Test dialogue", seg.text());
    }
}
