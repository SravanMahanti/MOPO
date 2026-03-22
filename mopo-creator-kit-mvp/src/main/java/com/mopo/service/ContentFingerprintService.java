package com.mopo.service;

import com.mopo.entity.ContentFingerprint;
import com.mopo.entity.Movie;
import com.mopo.repository.ContentFingerprintRepository;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Optional;

@Service
public class ContentFingerprintService {

    private static final Logger logger = LoggerFactory.getLogger(ContentFingerprintService.class);

    private final ContentFingerprintRepository fingerprintRepository;
    private final MovieRepository movieRepository;

    public ContentFingerprintService(ContentFingerprintRepository fingerprintRepository,
                                     MovieRepository movieRepository) {
        this.fingerprintRepository = fingerprintRepository;
        this.movieRepository = movieRepository;
    }

    /**
     * Generate a perceptual hash for a movie. This is a placeholder implementation
     * that uses SHA-256 of movie title + year + runtime. In production, this would
     * use actual video frame analysis with tools like FFmpeg and pHash.
     */
    public String generatePerceptualHash(String movieTitle, Integer releaseYear, Integer runtimeMinutes) {
        try {
            String input = String.format("%s_%d_%d", movieTitle, releaseYear != null ? releaseYear : 0, runtimeMinutes != null ? runtimeMinutes : 0);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));

            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }

            return hexString.toString();
        } catch (Exception e) {
            logger.error("Failed to generate perceptual hash for {}", movieTitle, e);
            return null;
        }
    }

    /**
     * Compare two hashes using Hamming distance (for binary/perceptual hashes).
     * Returns the similarity percentage (0-100).
     */
    public double compareHashes(String hash1, String hash2) {
        if (hash1 == null || hash2 == null || hash1.length() != hash2.length()) {
            return 0.0;
        }

        int differences = 0;
        for (int i = 0; i < hash1.length(); i++) {
            if (hash1.charAt(i) != hash2.charAt(i)) {
                differences++;
            }
        }

        double similarity = (1.0 - (differences / (double) hash1.length())) * 100;
        return Math.max(0.0, Math.min(100.0, similarity));
    }

    @Transactional
    public ContentFingerprint storeFingerprint(Long movieId, String hash, String fingerprintType) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            logger.warn("Attempted to store fingerprint for non-existent movie {}", movieId);
            return null;
        }

        // Check if fingerprint already exists
        if (fingerprintRepository.existsByMovieIdAndFingerprintHash(movieId, hash)) {
            logger.info("Fingerprint already exists for movie {} hash {}", movieId, hash);
            return null;
        }

        ContentFingerprint fingerprint = new ContentFingerprint(movieId, hash, fingerprintType);
        ContentFingerprint saved = fingerprintRepository.save(fingerprint);

        logger.info("Stored fingerprint {} for movie {} type {}", saved.getId(), movieId, fingerprintType);
        return saved;
    }

    public List<ContentFingerprint> findMatchingContent(String hash) {
        List<ContentFingerprint> matches = fingerprintRepository.findByFingerprintHash(hash);
        logger.debug("Found {} exact matches for hash {}", matches.size(), hash);
        return matches;
    }

    public List<ContentFingerprint> findSimilarContent(String hash, Double similarityThreshold) {
        // For now, return exact matches. In production, this would use more sophisticated
        // similarity algorithms to find near-duplicates.
        return findMatchingContent(hash);
    }

    public List<ContentFingerprint> getMovieFingerpints(Long movieId) {
        return fingerprintRepository.findByMovieId(movieId);
    }

    @Transactional
    public void storeMovieFingerprint(Long movieId, String movieTitle, Integer releaseYear, Integer runtimeMinutes) {
        String hash = generatePerceptualHash(movieTitle, releaseYear, runtimeMinutes);
        if (hash != null) {
            storeFingerprint(movieId, hash, "TITLE_HASH");
            logger.info("Generated and stored fingerprint for movie {} ({})", movieId, movieTitle);
        }
    }
}
