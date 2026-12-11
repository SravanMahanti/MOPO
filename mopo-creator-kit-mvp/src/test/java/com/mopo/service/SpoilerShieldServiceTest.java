package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Prompt-content tests (Dec 11, 2026): personalized review must carry the
 * user's real taste + CC0 context and must NOT carry TMDB description/rating;
 * spoiler check must carry the grounding instruction; heuristic fallbacks
 * must keep working when AI is unavailable.
 */
class SpoilerShieldServiceTest {

    private AiProviderService aiProvider;
    private MovieRepository movieRepo;
    private FanSocialService fanSocial;
    private CatalogContextService catalogContext;
    private SpoilerShieldService service;
    private Movie movie;

    @BeforeEach
    void setUp() {
        aiProvider = mock(AiProviderService.class);
        movieRepo = mock(MovieRepository.class);
        fanSocial = mock(FanSocialService.class);
        catalogContext = mock(CatalogContextService.class);
        service = new SpoilerShieldService(aiProvider, movieRepo, fanSocial,
                catalogContext, new ObjectMapper());

        movie = new Movie();
        movie.setId(1L);
        movie.setTitle("Jersey");
        movie.setReleaseDate(LocalDate.of(2019, 4, 19));
        movie.setGenre("Drama, Sport");
        movie.setDirector("TMDB Director Name");
        movie.setDescription("TMDB OVERVIEW SECRET TEXT that must never be prompted");
        movie.setTagline("TMDB tagline");
        movie.setTmdbRating(8.5);
        when(movieRepo.findById(1L)).thenReturn(Optional.of(movie));
        when(catalogContext.identify(movie)).thenReturn("Jersey (2019)");
    }

    @Test
    void personalizedReviewPromptHasTasteAndCc0ContextButNoTmdbFields() {
        when(catalogContext.contextForMovie(movie))
                .thenReturn("Telugu sports drama film, directed by Gowtam Tinnanuri (Wikidata, CC0).");
        when(catalogContext.tasteProfile(7L))
                .thenReturn("Favorite films: Magadheera (2009)\nTheir ratings: Arjun Reddy (2017): 5/5");
        when(aiProvider.sendMessageMedium(anyString(), anyString()))
                .thenReturn(Optional.of("Since you loved Magadheera..."));

        Map<String, Object> result = service.getPersonalizedReview(1L, 7L);

        assertEquals("ai", result.get("source"));
        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
        verify(aiProvider).sendMessageMedium(system.capture(), user.capture());
        String prompt = system.getValue() + "\n" + user.getValue();
        assertTrue(prompt.contains("Magadheera (2009)"), prompt);
        assertTrue(prompt.contains("Arjun Reddy (2017): 5/5"), prompt);
        assertTrue(prompt.contains("Wikidata, CC0"), prompt);
        assertFalse(prompt.contains("TMDB OVERVIEW SECRET TEXT"), prompt);
        assertFalse(prompt.contains("TMDB Director Name"), prompt);
        assertFalse(prompt.contains("TMDB tagline"), prompt);
        assertFalse(prompt.contains("8.5"), prompt);
        assertTrue(prompt.contains("Do not invent plot"), prompt);
    }

    @Test
    void personalizedReviewWithoutContextOrTasteSaysSo() {
        when(catalogContext.contextForMovie(movie)).thenReturn("");
        when(catalogContext.tasteProfile(7L)).thenReturn("");
        when(aiProvider.sendMessageMedium(anyString(), anyString()))
                .thenReturn(Optional.of("A general recommendation."));

        service.getPersonalizedReview(1L, 7L);

        ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
        verify(aiProvider).sendMessageMedium(anyString(), user.capture());
        assertTrue(user.getValue().contains("NONE available"), user.getValue());
        assertTrue(user.getValue().contains("no favorites"), user.getValue());
        assertFalse(user.getValue().contains("TMDB OVERVIEW"), user.getValue());
    }

    @Test
    void personalizedReviewHeuristicFallbackWhenAiUnavailable() {
        when(catalogContext.contextForMovie(movie)).thenReturn("");
        when(catalogContext.tasteProfile(7L)).thenReturn("");
        when(aiProvider.sendMessageMedium(anyString(), anyString())).thenReturn(Optional.empty());
        when(fanSocial.calculateGenreMatch(7L, "Drama, Sport")).thenReturn(72.0);

        Map<String, Object> result = service.getPersonalizedReview(1L, 7L);

        assertEquals("heuristic", result.get("source"));
        assertEquals(72.0, result.get("genreMatchPercentage"));
    }

    @Test
    void spoilerPromptIsGroundedInContextRecordWithUnknownInstruction() {
        when(catalogContext.contextForMovie(movie))
                .thenReturn("Telugu sports drama film (Wikidata, CC0).");
        when(aiProvider.sendMessageCheap(anyString(), anyString())).thenReturn(Optional.of(
                "{\"spoilerScore\":80,\"detectedSpoilers\":[\"ending\"],\"isSpoiler\":true,"
                        + "\"confidence\":90,\"redactionSuggestion\":\"***SPOILER***\"}"));

        Map<String, Object> result = service.analyzeSpoilerLevel("the ending reveals he dies", 1L);

        assertEquals(80, result.get("score"));
        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
        verify(aiProvider).sendMessageCheap(system.capture(), user.capture());
        String prompt = system.getValue() + "\n" + user.getValue();
        assertTrue(prompt.contains("Wikidata, CC0"), prompt);
        assertTrue(prompt.contains("Use ONLY the verified catalog context"), prompt);
        assertTrue(prompt.contains("unknown"), prompt);
        assertFalse(prompt.contains("TMDB OVERVIEW SECRET TEXT"), prompt);
        assertFalse(prompt.contains("Drama, Sport"), prompt);
    }

    @Test
    void spoilerWithoutContextUsesRelatedCatalogAndSaysNone() {
        when(catalogContext.contextForMovie(movie)).thenReturn("");
        when(catalogContext.retrieveSimilar("Jersey (2019)", false, 3))
                .thenReturn(List.of(new CatalogContextService.Candidate(
                        2L, "Majili", 2019, "Telugu romantic sports drama (CC0).")));
        when(aiProvider.sendMessageCheap(anyString(), anyString())).thenReturn(Optional.empty());

        // AI unavailable -> heuristic still answers.
        Map<String, Object> result = service.analyzeSpoilerLevel("what a plot twist ending", 1L);
        assertTrue((Integer) result.get("score") > 0);

        ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
        verify(aiProvider).sendMessageCheap(anyString(), user.capture());
        assertTrue(user.getValue().contains("NONE available"), user.getValue());
        assertTrue(user.getValue().contains("Majili"), user.getValue());
        assertTrue(user.getValue().contains("may NOT describe this film"), user.getValue());
    }
}
