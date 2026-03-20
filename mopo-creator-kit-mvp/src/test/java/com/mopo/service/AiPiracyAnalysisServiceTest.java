package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiPiracyAnalysisServiceTest {

    private AiPiracyAnalysisService service;
    private AiProviderService aiProviderService;

    @BeforeEach
    void setUp() {
        aiProviderService = mock(AiProviderService.class);
        when(aiProviderService.sendMessage(anyString(), anyString())).thenReturn(Optional.empty());
        service = new AiPiracyAnalysisService(aiProviderService, new ObjectMapper());
    }

    // -----------------------------------------------------------------------
    // Heuristic fallback tests (Claude not configured)
    // -----------------------------------------------------------------------

    @Test
    void testConfidenceScoreInRange() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://1337x.to/movie-download", "1337x.to", "Movie HD Download", "Free torrent");

        assertTrue(result.getConfidenceScore() >= 0.0 && result.getConfidenceScore() <= 1.0,
            "Confidence score must be in [0, 1]");
    }

    @Test
    void testNullInputsDoNotThrow() {
        assertDoesNotThrow(() -> service.analyze(null, null, null, null));
    }

    @Test
    void testNullInputsReturnValidResult() {
        AiPiracyAnalysisService.AiAnalysisResult result = service.analyze(null, null, null, null);

        assertNotNull(result);
        assertNotNull(result.getContentType());
        assertNotNull(result.getRiskLevel());
        assertNotNull(result.getAnalysisSummary());
        assertTrue(result.getConfidenceScore() >= 0.0 && result.getConfidenceScore() <= 1.0);
    }

    // -----------------------------------------------------------------------
    // High-confidence known piracy domains
    // -----------------------------------------------------------------------

    @Test
    void testKnownPiracyDomainScoresHigh() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://piratebay.org/movie", "piratebay.org", "Full Movie Download", null);

        assertTrue(result.getConfidenceScore() >= 0.70,
            "Known piracy domain should produce a high confidence score");
        assertEquals("HIGH", result.getRiskLevel());
    }

    @Test
    void testYtsDomainScoresHigh() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://yts.mx/movie", "yts.mx", "1080p Torrent Download", null);

        assertTrue(result.getConfidenceScore() >= 0.70);
        assertEquals("HIGH", result.getRiskLevel());
    }

    @Test
    void testTamilRockersDomainScoresHigh() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://tamilrockers.ws/new-movie", "tamilrockers.ws", "Leaked HD", null);

        assertTrue(result.getConfidenceScore() >= 0.70);
        assertEquals("HIGH", result.getRiskLevel());
    }

    // -----------------------------------------------------------------------
    // Risk level classification
    // -----------------------------------------------------------------------

    @Test
    void testRiskLevelIsOneOfExpectedValues() {
        String[] urls = {
            "https://1337x.to/movie", "https://example.com/movie",
            "https://unknown-site.net/watch"
        };
        for (String url : urls) {
            AiPiracyAnalysisService.AiAnalysisResult result = service.analyze(url, null, null, null);
            assertTrue(result.getRiskLevel().equals("HIGH")
                    || result.getRiskLevel().equals("MEDIUM")
                    || result.getRiskLevel().equals("LOW"),
                "Risk level must be HIGH, MEDIUM or LOW");
        }
    }

    @Test
    void testLowRiskForLegitSite() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://netflix.com/watch/movie", "netflix.com", "Watch on Netflix", null);

        assertEquals("LOW", result.getRiskLevel());
        assertTrue(result.getConfidenceScore() < 0.40);
    }

    // -----------------------------------------------------------------------
    // Content-type detection
    // -----------------------------------------------------------------------

    @Test
    void testTorrentContentTypeDetected() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://1337x.to/torrent/movie.html", "1337x.to",
                            "Movie torrent seeds peers", "Download torrent magnet");

        assertEquals("TORRENT", result.getContentType());
    }

    @Test
    void testStreamingContentTypeDetected() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://fmovies.to/watch/movie", "fmovies.to",
                            "Watch full movie online stream", "Watch online free");

        assertEquals("STREAMING", result.getContentType());
    }

    @Test
    void testDownloadContentTypeDetected() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://filmyzilla.com/download/movie", "filmyzilla.com",
                            "Movie direct download mega link", "Download dual audio");

        assertEquals("DOWNLOAD", result.getContentType());
    }

    @Test
    void testCamPrintContentTypeDetected() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://tamilrockers.ws/cam/movie", "tamilrockers.ws",
                            "Movie hdcam leaked dvdscr", "tamilrockers leaked cam print");

        assertEquals("CAM_PRINT", result.getContentType());
    }

    @Test
    void testContentTypeIsOneOfExpectedValues() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://example.com", null, null, null);

        assertTrue(result.getContentType().equals("TORRENT")
                || result.getContentType().equals("STREAMING")
                || result.getContentType().equals("DOWNLOAD")
                || result.getContentType().equals("CAM_PRINT"),
            "Content type must be one of the expected values");
    }

    // -----------------------------------------------------------------------
    // Analysis summary
    // -----------------------------------------------------------------------

    @Test
    void testAnalysisSummaryNotNull() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://1337x.to/movie", "1337x", "HD Torrent", "download torrent free");

        assertNotNull(result.getAnalysisSummary());
        assertFalse(result.getAnalysisSummary().isBlank());
    }

    @Test
    void testAnalysisSummaryContainsRiskLevel() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://piratebay.org/movie", "piratebay", "Full movie download", null);

        String summary = result.getAnalysisSummary().toLowerCase();
        assertTrue(summary.contains(result.getRiskLevel().toLowerCase()),
            "Summary should mention the risk level");
    }

    @Test
    void testAnalysisSummaryContainsContentType() {
        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://1337x.to/torrent/seeds/peers", "1337x.to", "torrent magnet", null);

        assertTrue(result.getAnalysisSummary().contains(result.getContentType()),
            "Summary should mention the detected content type");
    }

    // -----------------------------------------------------------------------
    // Boundary / edge cases
    // -----------------------------------------------------------------------

    @Test
    void testEmptyStringsReturnValidResult() {
        AiPiracyAnalysisService.AiAnalysisResult result = service.analyze("", "", "", "");

        assertNotNull(result);
        assertTrue(result.getConfidenceScore() >= 0.0 && result.getConfidenceScore() <= 1.0);
    }

    @Test
    void testHighKeywordDensityRaisesScore() {
        String title = "download torrent free watch full movie hd 1080p pirated leaked";
        String desc  = "download torrent streaming free pirated leaked cam print";
        AiPiracyAnalysisService.AiAnalysisResult low =
            service.analyze("https://example.com", "example.com", "Some Movie", "A great film");
        AiPiracyAnalysisService.AiAnalysisResult high =
            service.analyze("https://example.com", "example.com", title, desc);

        assertTrue(high.getConfidenceScore() > low.getConfidenceScore(),
            "Higher keyword density should produce a higher confidence score");
    }

    // -----------------------------------------------------------------------
    // LLM classification path (Claude configured and responds)
    // -----------------------------------------------------------------------

    @Test
    void testLlmClassificationParsesValidResponse() {
        String llmJson = """
            {
              "isPiracy": true,
              "confidenceScore": 0.92,
              "contentType": "TORRENT",
              "riskLevel": "HIGH",
              "analysisSummary": "1337x.to is a well-known torrent index."
            }
            """;
        when(aiProviderService.sendMessage(anyString(), anyString())).thenReturn(Optional.of(llmJson));

        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://1337x.to/movie", "1337x.to", "Movie Torrent", "seeds peers");

        assertEquals(0.92, result.getConfidenceScore(), 0.001);
        assertEquals("TORRENT", result.getContentType());
        assertEquals("HIGH", result.getRiskLevel());
        assertTrue(result.isPiracy());
        assertTrue(result.getAnalysisSummary().contains("1337x.to"));
    }

    @Test
    void testLlmClassificationLegitimateResult() {
        String llmJson = """
            {
              "isPiracy": false,
              "confidenceScore": 0.05,
              "contentType": "LEGITIMATE",
              "riskLevel": "NONE",
              "analysisSummary": "Netflix is a legitimate streaming platform."
            }
            """;
        when(aiProviderService.sendMessage(anyString(), anyString())).thenReturn(Optional.of(llmJson));

        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://netflix.com/movie", "netflix.com", "Watch on Netflix", "Official");

        assertFalse(result.isPiracy());
        assertEquals("LEGITIMATE", result.getContentType());
        assertEquals("NONE", result.getRiskLevel());
    }

    @Test
    void testFallsBackToHeuristicWhenLlmReturnsGarbage() {
        when(aiProviderService.sendMessage(anyString(), anyString())).thenReturn(Optional.of("not valid json at all"));

        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://1337x.to/movie", "1337x.to", "Torrent Download", null);

        assertNotNull(result);
        assertTrue(result.getConfidenceScore() >= 0.70, "Should fall back to heuristic high score for 1337x");
    }

    @Test
    void testFallsBackToHeuristicWhenLlmThrows() {
        when(aiProviderService.sendMessage(anyString(), anyString())).thenThrow(new RuntimeException("API error"));

        AiPiracyAnalysisService.AiAnalysisResult result =
            service.analyze("https://piratebay.org/movie", "piratebay", "Full Movie", null);

        assertNotNull(result);
        assertTrue(result.getConfidenceScore() >= 0.70);
    }

    @Test
    void testIsPiracyFieldForHeuristic() {
        AiPiracyAnalysisService.AiAnalysisResult highResult =
            service.analyze("https://1337x.to/movie", "1337x.to", "Download", null);
        assertTrue(highResult.isPiracy());

        AiPiracyAnalysisService.AiAnalysisResult lowResult =
            service.analyze("https://example.com/page", "example.com", "Normal Page", "normal content");
        assertFalse(lowResult.isPiracy(), "Low confidence should not be flagged as piracy");
    }
}
