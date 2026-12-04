package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * IMDb small additions (Dec 4): per-movie trivia, quotes, and the box
 * office & awards strip, plus helpful votes on reviews. Trivia and
 * quotes are submitted unapproved and only shown once an admin approves
 * them, so junk never lands on a movie page.
 */
@Service
public class MovieExtrasService {

    private final MovieRepository movieRepository;
    private final MovieTriviaRepository triviaRepository;
    private final MovieQuoteRepository quoteRepository;
    private final MovieBoxOfficeRepository boxOfficeRepository;
    private final MovieReviewRepository reviewRepository;
    private final ReviewHelpfulVoteRepository helpfulVoteRepository;

    public MovieExtrasService(MovieRepository movieRepository,
                              MovieTriviaRepository triviaRepository,
                              MovieQuoteRepository quoteRepository,
                              MovieBoxOfficeRepository boxOfficeRepository,
                              MovieReviewRepository reviewRepository,
                              ReviewHelpfulVoteRepository helpfulVoteRepository) {
        this.movieRepository = movieRepository;
        this.triviaRepository = triviaRepository;
        this.quoteRepository = quoteRepository;
        this.boxOfficeRepository = boxOfficeRepository;
        this.reviewRepository = reviewRepository;
        this.helpfulVoteRepository = helpfulVoteRepository;
    }

    // ──── Trivia ────

    public List<Map<String, Object>> listApprovedTrivia(Long movieId) {
        requireMovie(movieId);
        return triviaRepository.findByMovieIdAndApprovedTrueOrderByCreatedAtDesc(movieId).stream()
                .map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", t.getId());
                    m.put("movieId", movieId);
                    m.put("fact", t.getFact());
                    m.put("submittedByName", t.getSubmittedBy() != null ? t.getSubmittedBy().getName() : null);
                    m.put("approved", true);
                    m.put("createdAt", t.getCreatedAt() != null ? t.getCreatedAt().toString() : null);
                    return m;
                })
                .toList();
    }

    @Transactional
    public MovieTrivia submitTrivia(Long movieId, User user, String fact) {
        Movie movie = requireMovie(movieId);
        if (fact == null || fact.isBlank()) {
            throw new IllegalArgumentException("fact is required");
        }
        if (fact.trim().length() > 1000) {
            throw new IllegalArgumentException("fact is too long (max 1000 characters)");
        }
        return triviaRepository.save(new MovieTrivia(movie, fact.trim(), user));
    }

    @Transactional
    public MovieTrivia approveTrivia(Long triviaId) {
        MovieTrivia trivia = triviaRepository.findById(triviaId)
                .orElseThrow(() -> new IllegalArgumentException("Trivia not found"));
        trivia.setApproved(true);
        return triviaRepository.save(trivia);
    }

    // ──── Quotes ────

    public List<Map<String, Object>> listApprovedQuotes(Long movieId) {
        requireMovie(movieId);
        return quoteRepository.findByMovieIdAndApprovedTrueOrderByCreatedAtDesc(movieId).stream()
                .map(q -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", q.getId());
                    m.put("movieId", movieId);
                    m.put("quote", q.getQuote());
                    m.put("character", q.getCharacter());
                    m.put("submittedByName", q.getSubmittedBy() != null ? q.getSubmittedBy().getName() : null);
                    m.put("approved", true);
                    m.put("createdAt", q.getCreatedAt() != null ? q.getCreatedAt().toString() : null);
                    return m;
                })
                .toList();
    }

    @Transactional
    public MovieQuote submitQuote(Long movieId, User user, String quote, String character) {
        Movie movie = requireMovie(movieId);
        if (quote == null || quote.isBlank()) {
            throw new IllegalArgumentException("quote is required");
        }
        if (quote.trim().length() > 1000) {
            throw new IllegalArgumentException("quote is too long (max 1000 characters)");
        }
        return quoteRepository.save(new MovieQuote(movie, quote.trim(),
                character != null && !character.isBlank() ? character.trim() : null, user));
    }

    @Transactional
    public MovieQuote approveQuote(Long quoteId) {
        MovieQuote quote = quoteRepository.findById(quoteId)
                .orElseThrow(() -> new IllegalArgumentException("Quote not found"));
        quote.setApproved(true);
        return quoteRepository.save(quote);
    }

    // ──── Box office & awards ────

    /**
     * The strip for a movie page. A producer-entered row wins; otherwise
     * the movie's TMDB budget/revenue is shown with source TMDB; when
     * neither exists the caller gets an empty Optional (HTTP 404).
     */
    public Optional<Map<String, Object>> getBoxOffice(Long movieId) {
        Movie movie = requireMovie(movieId);
        Optional<MovieBoxOffice> row = boxOfficeRepository.findByMovieId(movieId);
        if (row.isPresent()) {
            MovieBoxOffice b = row.get();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("movieId", movieId);
            m.put("budget", b.getBudget());
            m.put("openingGross", b.getOpeningGross());
            m.put("worldwideGross", b.getWorldwideGross());
            m.put("awardsLine", b.getAwardsLine());
            m.put("source", b.getSource().name());
            return Optional.of(m);
        }
        if (movie.getBudget() != null || movie.getRevenue() != null) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("movieId", movieId);
            m.put("budget", movie.getBudget());
            m.put("openingGross", null);
            m.put("worldwideGross", movie.getRevenue());
            m.put("awardsLine", null);
            m.put("source", BoxOfficeSource.TMDB.name());
            return Optional.of(m);
        }
        return Optional.empty();
    }

    /** Studio sets the strip; always stored as producer-reported. */
    @Transactional
    public Map<String, Object> setBoxOffice(Long movieId, Map<String, Object> fields) {
        Movie movie = requireMovie(movieId);
        BigDecimal budget = decimal(fields.get("budget"));
        BigDecimal openingGross = decimal(fields.get("openingGross"));
        BigDecimal worldwideGross = decimal(fields.get("worldwideGross"));
        String awardsLine = fields.get("awardsLine") != null
                ? fields.get("awardsLine").toString().trim() : null;
        if (budget == null && openingGross == null && worldwideGross == null
                && (awardsLine == null || awardsLine.isEmpty())) {
            throw new IllegalArgumentException(
                    "Provide at least one of budget, openingGross, worldwideGross, awardsLine");
        }
        MovieBoxOffice row = boxOfficeRepository.findByMovieId(movieId)
                .orElseGet(() -> new MovieBoxOffice(movie));
        if (budget != null) row.setBudget(budget);
        if (openingGross != null) row.setOpeningGross(openingGross);
        if (worldwideGross != null) row.setWorldwideGross(worldwideGross);
        if (awardsLine != null && !awardsLine.isEmpty()) row.setAwardsLine(awardsLine);
        row.setSource(BoxOfficeSource.PRODUCER);
        row.setUpdatedAt(LocalDateTime.now());
        boxOfficeRepository.save(row);
        return getBoxOffice(movieId).orElseThrow();
    }

    private BigDecimal decimal(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        String text = value.toString().trim();
        if (text.isEmpty()) return null;
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a number: " + value);
        }
    }

    // ──── Helpful votes on reviews ────

    /** One helpful vote per user per review (repeat → 400). */
    @Transactional
    public long markReviewHelpful(Long reviewId, User user) {
        MovieReview review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("Review not found"));
        if (helpfulVoteRepository.existsByReviewIdAndUserId(reviewId, user.getId())) {
            throw new IllegalStateException("You have already marked this review helpful");
        }
        helpfulVoteRepository.save(new ReviewHelpfulVote(review, user));
        return helpfulVoteRepository.countByReviewId(reviewId);
    }

    public long getHelpfulCount(Long reviewId) {
        return helpfulVoteRepository.countByReviewId(reviewId);
    }

    private Movie requireMovie(Long movieId) {
        return movieRepository.findById(movieId)
                .orElseThrow(() -> new IllegalArgumentException("Movie not found"));
    }
}
