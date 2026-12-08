package com.mopo.service;

import com.mopo.entity.FanFavorite;
import com.mopo.entity.Movie;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.FanFavoriteRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Fix round 7: "Because you liked" recommendations had the SAME flaw NB-8
 * had on the detail page (fixed Dec 7, 2026).
 *
 * Root cause: RecommendationService.findSimilarMovies matched the primary
 * genre with NO language constraint and returned the union in insertion
 * order — so a Telugu favorite's "Because you liked" section filled with
 * foreign dramas, and the same junk 10.0-rated titles topped every list.
 * (The exact-language union via findByLanguageAndIdNot did not help: it
 * only matched the whole language string exactly, e.g. "English, Telugu"
 * never matched plain "Telugu".)
 *
 * The fix mirrors NB-8: same language is a hard filter, ranking is
 * shared-genre count (+2 each) and same director (+3), ties break by
 * popularity then rating. These tests pin that contract — including the
 * end-to-end getBecauseYouLiked path that renders the B2C sections.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb-because;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@Transactional
class BecauseYouLikedTest {

    @Autowired
    private RecommendationService recommendationService;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FanFavoriteRepository fanFavoriteRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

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
    void becauseYouLikedForTeluguSourceIsTeluguOnlyAndRankedBySimilarity() {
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

        List<Movie> similar = recommendationService.findSimilarMovies(source, Set.of(source.getId()));

        assertEquals(4, similar.size());
        assertEquals("Same Director Drama", similar.get(0).getTitle());
        assertEquals("Telugu Drama Hit", similar.get(1).getTitle());
        assertEquals("Telugu Action Hit", similar.get(2).getTitle());
        assertEquals("Telugu Junk Ten", similar.get(3).getTitle());
        assertTrue(similar.stream().allMatch(m -> "Telugu".equals(m.getLanguage())));
    }

    @Test
    void genreLessSourceGetsSameLanguageBackfill() {
        Movie source = movie("No Genre Film", "None", "Telugu", null, 0.0, 0, 1.0);
        movie("Telugu Popular", "Comedy", "Telugu", "Dir G", 7.0, 200, 50.0);
        // More popular, but English: must never appear for a Telugu source.
        movie("English Popular", "Comedy", "English", "Dir H", 9.0, 800, 99.0);

        List<Movie> similar = recommendationService.findSimilarMovies(source, Set.of(source.getId()));

        assertEquals(1, similar.size());
        assertEquals("Telugu Popular", similar.get(0).getTitle());
    }

    @Test
    void multiLanguageSourceMatchesOnAnyLanguageToken() {
        Movie source = movie("Dual Language Film", "Action", "English, Telugu", "Dir I", 7.0, 100, 50.0);
        movie("Telugu Action", "Action", "Telugu", "Dir J", 7.0, 100, 30.0);
        movie("English Action", "Action", "English", "Dir K", 7.0, 100, 40.0);
        // Shares the genre but none of the source's languages.
        movie("Tamil Action", "Action", "Tamil", "Dir L", 7.0, 100, 50.0);

        List<Movie> similar = recommendationService.findSimilarMovies(source, Set.of(source.getId()));

        assertEquals(2, similar.size());
        assertEquals("English Action", similar.get(0).getTitle());
        assertEquals("Telugu Action", similar.get(1).getTitle());
    }

    @Test
    void getBecauseYouLikedSectionIsTeluguOnly() {
        Movie source = movie("Source Drama", "Drama", "Telugu", "Dir A", 7.0, 100, 50.0);
        movie("English Drama", "Drama", "English", "Dir B", 10.0, 1, 5.0);
        movie("Telugu Drama Hit", "Drama", "Telugu", "Dir D", 7.5, 500, 80.0);
        movie("Same Director Drama", "Drama", "Telugu", "Dir A", 6.0, 50, 10.0);

        User fan = userRepository.save(new User("Fan One", "because-fan@example.com",
                passwordEncoder.encode("password"), UserRole.B2C_USER, null));
        fanFavoriteRepository.save(new FanFavorite(fan, source));

        Map<Movie, List<Movie>> sections = recommendationService.getBecauseYouLiked(fan);

        assertEquals(1, sections.size());
        List<Movie> similar = sections.get(source);
        assertNotNull(similar);
        assertEquals(2, similar.size());
        assertEquals("Same Director Drama", similar.get(0).getTitle());
        assertEquals("Telugu Drama Hit", similar.get(1).getTitle());
        assertTrue(similar.stream().allMatch(m -> "Telugu".equals(m.getLanguage())));
    }
}
