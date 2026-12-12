package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.MoodJourney;
import com.mopo.repository.MoodJourneyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Mood journey grounding + voice/story intent tests (Dec 11, 2026):
 * candidates are retrieved first, invented AI films are dropped and
 * backfilled, intent parsing handles breakup→happy and Telugu/English
 * code-switching, and the raw story is never persisted.
 */
class MoodJourneyServiceTest {

    private AiProviderService aiProvider;
    private MoodJourneyRepository journeyRepo;
    private CatalogContextService catalogContext;
    private MoodJourneyService service;

    private final List<CatalogContextService.Candidate> candidates = List.of(
            new CatalogContextService.Candidate(1L, "Comedy One", 2021, "Telugu comedy (CC0)."),
            new CatalogContextService.Candidate(2L, "Family Two", 2020, ""),
            new CatalogContextService.Candidate(3L, "Comedy Three", 2019, ""),
            new CatalogContextService.Candidate(4L, "Family Four", 2018, ""));

    @BeforeEach
    void setUp() {
        aiProvider = mock(AiProviderService.class);
        journeyRepo = mock(MoodJourneyRepository.class);
        catalogContext = mock(CatalogContextService.class);
        service = new MoodJourneyService(aiProvider, journeyRepo, catalogContext, new ObjectMapper());
        when(journeyRepo.save(any(MoodJourney.class))).thenAnswer(inv -> inv.getArgument(0));
        when(catalogContext.retrieveCandidatesForMood(anyString(), anyList(), anyInt(), any()))
                .thenReturn(candidates);
        // AI unavailable by default; tests opt in.
        when(aiProvider.sendMessageCheap(anyString(), anyString())).thenReturn(Optional.empty());
    }

    // ─── intent parsing (heuristic fallback) ───

    @Test
    void breakupToHappyIntentAvoidsSadRomancePrefersComedy() {
        MoodJourneyService.MoodIntent intent = service.parseIntent(
                "my mood is bad, I recently had a breakup, but I want a movie that makes me happy");

        assertEquals("sad", intent.currentMood());
        assertEquals("happy", intent.desiredFeeling());
        assertTrue(intent.avoidThemes().contains("romance"), intent.toString());
        assertTrue(intent.avoidThemes().contains("sad"), intent.toString());

        List<String> genres = MoodJourneyService.genresForIntent(intent);
        assertTrue(genres.contains("comedy"), genres.toString());
        assertFalse(genres.contains("romance"), genres.toString());
        assertFalse(genres.contains("drama"), genres.toString());
        assertFalse(intent.acknowledgement().isBlank());
    }

    @Test
    void codeSwitchTeluguEnglishIntent() {
        MoodJourneyService.MoodIntent intent = service.parseIntent(
                "mood bagaledu, konchem navvukovali, telugu movie chudali");

        assertEquals("sad", intent.currentMood());
        assertEquals("happy", intent.desiredFeeling());
        assertEquals("telugu", intent.languagePreference());
    }

    @Test
    void stressedWantsRelaxNoHorror() {
        MoodJourneyService.MoodIntent intent = service.parseIntent(
                "full tension ga undi, relax avvali, horror vaddu");

        assertEquals("stressed", intent.currentMood());
        assertEquals("relaxed", intent.desiredFeeling());
        assertTrue(intent.avoidThemes().contains("horror"), intent.toString());
        assertFalse(MoodJourneyService.genresForIntent(intent).contains("horror"));
    }

    @Test
    void aiIntentParseUsedWhenAvailableAndAcknowledgementFiltered() {
        when(aiProvider.sendMessageCheap(anyString(), anyString())).thenReturn(Optional.of(
                "{\"currentMood\":\"sad\",\"avoidThemes\":[\"romance\"],\"desiredFeeling\":\"happy\","
                        + "\"languagePreference\":\"telugu\",\"eraPreference\":null,\"maxDurationMinutes\":120,"
                        + "\"acknowledgement\":\"This therapy will heal you completely.\"}"));

        MoodJourneyService.MoodIntent intent = service.parseIntent("some story");

        assertEquals("sad", intent.currentMood());
        assertEquals("happy", intent.desiredFeeling());
        assertEquals(120, intent.maxDurationMinutes());
        // Therapy/healing claims are replaced with the safe template.
        assertFalse(intent.acknowledgement().toLowerCase().contains("therapy"));
        assertFalse(intent.acknowledgement().toLowerCase().contains("heal"));
    }

    // ─── journey generation / validation ───

    @Test
    void inventedAiFilmsDroppedAndBackfilledFromCandidates() {
        // First cheap call = intent parse (empty -> heuristic), second = journey.
        when(aiProvider.sendMessageCheap(anyString(), anyString()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of("{\"films\":["
                        + "{\"movieId\":2,\"title\":\"Family Two\",\"reason\":\"warm\",\"emotionalRole\":\"comfort\"},"
                        + "{\"movieId\":999,\"title\":\"Invented Blockbuster\",\"reason\":\"fake\",\"emotionalRole\":\"uplift\"},"
                        + "{\"title\":\"Also Invented\",\"reason\":\"fake\",\"emotionalRole\":\"uplift\"}"
                        + "],\"arcExplanation\":\"arc\"}"));

        MoodJourneyService.JourneyResult result = service.generateJourneyWithIntent(
                "my mood is bad, I recently had a breakup, but I want a movie that makes me happy", 7L);

        List<Object> ids = result.films().stream().map(f -> f.get("movieId")).toList();
        assertEquals(2L, ids.get(0));
        assertFalse(ids.contains(999L), ids.toString());
        assertTrue(result.films().size() >= 3, result.films().toString()); // backfilled
        assertTrue(ids.stream().allMatch(id -> List.of(1L, 2L, 3L, 4L).contains(id)));
    }

    @Test
    void journeyPromptContainsOnlyCandidatesAndAvoidList() {
        when(aiProvider.sendMessageCheap(anyString(), anyString()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of("{\"films\":[{\"movieId\":1,\"title\":\"Comedy One\","
                        + "\"reason\":\"funny\",\"emotionalRole\":\"uplift\"}]}"));

        service.generateJourneyWithIntent(
                "my mood is bad, I recently had a breakup, but I want a movie that makes me happy", 7L);

        ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
        verify(aiProvider, times(2)).sendMessageCheap(anyString(), user.capture());
        String journeyPrompt = user.getAllValues().get(1);
        assertTrue(journeyPrompt.contains("movieId 1: Comedy One (2021)"), journeyPrompt);
        assertTrue(journeyPrompt.contains("Avoid these themes: romance, sad"), journeyPrompt);
        assertTrue(journeyPrompt.contains("They want to feel: happy"), journeyPrompt);
        // Raw story never reaches the journey prompt either.
        assertFalse(journeyPrompt.contains("breakup"), journeyPrompt);
    }

    @Test
    void fallbackJourneyIsCandidateListWithDesiredFeelingReasons() {
        MoodJourneyService.JourneyResult result = service.generateJourneyWithIntent(
                "mood bagaledu, navvukovali", 7L);

        assertEquals(4, result.films().size());
        assertEquals("Comedy One", result.films().get(0).get("title"));
        assertTrue(result.films().get(0).get("reason").toString().contains("happy"));
        assertFalse(result.intent().acknowledgement().isBlank());
    }

    @Test
    void rawStoryIsNotPersistedOnlyIntentSummary() {
        String story = "my mood is bad, I recently had a breakup, but I want a movie that makes me happy";
        MoodJourneyService.JourneyResult result = service.generateJourneyWithIntent(story, 7L);

        String persisted = result.journey().getMoodDescription();
        assertFalse(persisted.contains("breakup"), persisted);
        assertTrue(persisted.contains("mood:sad"), persisted);
        assertTrue(persisted.contains("desired:happy"), persisted);
        assertTrue(persisted.contains("avoid:romance,sad"), persisted);
    }

    @Test
    void validateAiFilmsCapsAtFiveAndDedupes() {
        List<CatalogContextService.Candidate> many = List.of(
                new CatalogContextService.Candidate(1L, "A", 2020, ""),
                new CatalogContextService.Candidate(2L, "B", 2020, ""),
                new CatalogContextService.Candidate(3L, "C", 2020, ""),
                new CatalogContextService.Candidate(4L, "D", 2020, ""),
                new CatalogContextService.Candidate(5L, "E", 2020, ""),
                new CatalogContextService.Candidate(6L, "F", 2020, ""));
        String ai = "{\"films\":["
                + "{\"movieId\":1,\"title\":\"A\"},{\"movieId\":1,\"title\":\"A\"},"
                + "{\"movieId\":2,\"title\":\"B\"},{\"movieId\":3,\"title\":\"C\"},"
                + "{\"movieId\":4,\"title\":\"D\"},{\"movieId\":5,\"title\":\"E\"},"
                + "{\"movieId\":6,\"title\":\"F\"}]}";

        List<Map<String, Object>> films = service.validateAiFilms(ai, many);

        assertEquals(5, films.size());
        assertEquals(5, films.stream().map(f -> f.get("movieId")).distinct().count());
    }
}
