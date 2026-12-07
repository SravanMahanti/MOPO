package com.mopo.controller.api.v1;

import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * NB-8: "Similar movies" on a Telugu movie's detail page showed random
 * English (and Tamil/Bengali/Korean) movies.
 *
 * Root cause, proven live Dec 7, 2026 (Bhari id 2214 returned English
 * "God with Us", Tamil "Appa Kutty", Bengali "Sadhak Bamakhyapa" and Korean
 * "PERFECT STORM"): the finder matched the primary genre with NO language
 * constraint, then sorted the whole mixed set by raw tmdbRating — so a
 * 10.0/1-vote foreign drama outranked Telugu titles. It also returned
 * nearly the same 10 junk 10.0-rated titles for every movie, because the
 * global rating sort dominated and genre/language barely mattered.
 *
 * The fix: same language is a hard filter, ranking is shared-genre count
 * (+2 each) and same director (+3), ties break by popularity then rating.
 * These tests pin that contract.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb-similar;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@Transactional
class SimilarMoviesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MovieRepository movieRepository;

    private Movie movie(String title, String genre, String language, String director,
                        Double rating, Integer votes, Double popularity) {
        Movie m = new Movie(title, "test", "", LocalDate.of(2026, 1, 1));
        m.setGenre(genre);
        m.setLanguage(language);
        m.setDirector(director);
        m.setTmdbRating(rating);
        m.setTmdbVoteCount(votes);
        m.setPopularity(popularity);
        return movieRepository.save(m);
    }

    @Test
    void similarMoviesForTeluguSourceAreTeluguAndRankedBySimilarity() throws Exception {
        Movie source = movie("Source Drama", "Drama", "Telugu", "Dir A", 7.0, 100, 50.0);
        // Foreign dramas with the junk 10.0/1-vote profile that used to top the list.
        movie("English Drama", "Drama", "English", "Dir B", 10.0, 1, 5.0);
        movie("Tamil Drama", "Drama", "Tamil", "Dir C", 10.0, 3, 5.0);
        // Same-genre Telugu hit: modest rating, genuinely popular.
        movie("Telugu Drama Hit", "Drama", "Telugu", "Dir D", 7.5, 500, 80.0);
        // Different genre, most popular Telugu title in the set.
        movie("Telugu Action Hit", "Action", "Telugu", "Dir E", 8.0, 900, 120.0);
        // Same genre AND same director: the most similar title.
        movie("Same Director Drama", "Drama", "Telugu", "Dir A", 6.0, 50, 10.0);
        // Same language but different genre, junk 10.0/1-vote: must NOT outrank
        // the popular titles — popularity, not raw rating, breaks ties.
        movie("Telugu Junk Ten", "Romance", "Telugu", "Dir F", 10.0, 1, 0.7);

        mockMvc.perform(get("/api/v1/recommendations/movies/" + source.getId() + "/similar")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].title").value("Same Director Drama"))
                .andExpect(jsonPath("$.data[1].title").value("Telugu Drama Hit"))
                .andExpect(jsonPath("$.data[2].title").value("Telugu Action Hit"))
                .andExpect(jsonPath("$.data[3].title").value("Telugu Junk Ten"))
                .andExpect(jsonPath("$.data[0].language").value("Telugu"))
                .andExpect(jsonPath("$.data[1].language").value("Telugu"))
                .andExpect(jsonPath("$.data[2].language").value("Telugu"))
                .andExpect(jsonPath("$.data[3].language").value("Telugu"));
    }

    @Test
    void genreLessSourceGetsSameLanguageBackfill() throws Exception {
        Movie source = movie("No Genre Film", "None", "Telugu", null, 0.0, 0, 1.0);
        movie("Telugu Popular", "Comedy", "Telugu", "Dir G", 7.0, 200, 50.0);
        // More popular, but English: must never appear for a Telugu source.
        movie("English Popular", "Comedy", "English", "Dir H", 9.0, 800, 99.0);

        mockMvc.perform(get("/api/v1/recommendations/movies/" + source.getId() + "/similar")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Telugu Popular"));
    }

    @Test
    void multiLanguageSourceMatchesOnAnyLanguageToken() throws Exception {
        Movie source = movie("Dual Language Film", "Action", "English, Telugu", "Dir I", 7.0, 100, 50.0);
        movie("Telugu Action", "Action", "Telugu", "Dir J", 7.0, 100, 30.0);
        movie("English Action", "Action", "English", "Dir K", 7.0, 100, 40.0);
        // Shares the genre but none of the source's languages.
        movie("Tamil Action", "Action", "Tamil", "Dir L", 7.0, 100, 50.0);

        mockMvc.perform(get("/api/v1/recommendations/movies/" + source.getId() + "/similar")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].title").value("English Action"))
                .andExpect(jsonPath("$.data[1].title").value("Telugu Action"));
    }
}
