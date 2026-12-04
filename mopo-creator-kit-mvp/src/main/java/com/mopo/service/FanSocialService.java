package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class FanSocialService {

    private final MovieReviewRepository movieReviewRepository;
    private final FanCommentRepository fanCommentRepository;
    private final FanFollowRepository fanFollowRepository;
    private final FanActivityRepository fanActivityRepository;
    private final UserRepository userRepository;
    private final MovieRepository movieRepository;
    private final NotificationService notificationService;
    private final GamificationService gamificationService;

    public FanSocialService(MovieReviewRepository movieReviewRepository,
                            FanCommentRepository fanCommentRepository,
                            FanFollowRepository fanFollowRepository,
                            FanActivityRepository fanActivityRepository,
                            UserRepository userRepository,
                            MovieRepository movieRepository,
                            NotificationService notificationService,
                            GamificationService gamificationService) {
        this.movieReviewRepository = movieReviewRepository;
        this.fanCommentRepository = fanCommentRepository;
        this.fanFollowRepository = fanFollowRepository;
        this.fanActivityRepository = fanActivityRepository;
        this.userRepository = userRepository;
        this.movieRepository = movieRepository;
        this.notificationService = notificationService;
        this.gamificationService = gamificationService;
    }

    // ──── Reviews ────

    @Transactional
    public MovieReview submitReview(User user, Long movieId, Integer rating, String reviewText) {
        return submitReview(user, movieId, rating, reviewText, null);
    }

    /**
     * IMDb item 5: {@code spoiler} is tri-state — null leaves the stored
     * flag alone (a rating-only update must not clear a spoiler flag),
     * true/false sets it.
     */
    @Transactional
    public MovieReview submitReview(User user, Long movieId, Integer rating, String reviewText, Boolean spoiler) {
        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new IllegalArgumentException("Movie not found"));

        Optional<MovieReview> existing = movieReviewRepository.findByUserIdAndMovieId(user.getId(), movieId);

        MovieReview review;
        boolean isNew = false;
        if (existing.isPresent()) {
            review = existing.get();
            review.setRating(rating);
            review.setReviewText(reviewText);
            if (spoiler != null) {
                review.setSpoiler(spoiler);
            }
            review.setUpdatedAt(LocalDateTime.now());
        } else {
            review = new MovieReview(user, movie, rating, reviewText);
            if (spoiler != null) {
                review.setSpoiler(spoiler);
            }
            fanActivityRepository.save(new FanActivity(user, movie, "REVIEW"));
            isNew = true;
        }

        MovieReview saved = movieReviewRepository.save(review);
        if (isNew) {
            gamificationService.awardPointsForReview(user, movieId);
        }
        return saved;
    }

    /**
     * IMDb item 4 (star ratings small core): rate 1–10 without writing
     * review text. Reuses the one-review-per-user upsert, so a movie's
     * average always counts each user once; existing review text is kept.
     */
    @Transactional
    public MovieReview submitRating(User user, Long movieId, Integer stars) {
        Optional<MovieReview> existing = movieReviewRepository.findByUserIdAndMovieId(user.getId(), movieId);
        String keepText = existing.map(MovieReview::getReviewText).orElse(null);
        Boolean keepSpoiler = existing.map(MovieReview::isSpoiler).orElse(null);
        return submitReview(user, movieId, stars, keepText, keepSpoiler);
    }

    public List<MovieReview> getMovieReviews(Long movieId) {
        return movieReviewRepository.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    public List<MovieReview> getUserReviews(Long userId) {
        return movieReviewRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public Optional<MovieReview> getUserReviewForMovie(Long userId, Long movieId) {
        return movieReviewRepository.findByUserIdAndMovieId(userId, movieId);
    }

    public Double getAverageRating(Long movieId) {
        return movieReviewRepository.findAverageRatingByMovieId(movieId);
    }

    public long getReviewCount(Long movieId) {
        return movieReviewRepository.countByMovieId(movieId);
    }

    // ──── Comments ────

    @Transactional
    public FanComment addMovieComment(User user, Long movieId, String commentText) {
        return addMovieComment(user, movieId, commentText, null);
    }

    /** IMDb item 5: {@code spoiler} null leaves the flag at its default (false for a new comment). */
    @Transactional
    public FanComment addMovieComment(User user, Long movieId, String commentText, Boolean spoiler) {
        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new IllegalArgumentException("Movie not found"));

        FanComment comment = new FanComment(user, movie, commentText);
        if (spoiler != null) {
            comment.setSpoiler(spoiler);
        }
        fanActivityRepository.save(new FanActivity(user, movie, "COMMENT"));
        FanComment saved = fanCommentRepository.save(comment);
        gamificationService.awardPointsForComment(user, movieId);
        return saved;
    }

    @Transactional
    public FanComment addPromotionComment(User user, Promotion promotion, String commentText) {
        FanComment comment = new FanComment(user, promotion, commentText);
        fanActivityRepository.save(new FanActivity(user, promotion, "COMMENT"));
        FanComment saved = fanCommentRepository.save(comment);
        gamificationService.awardPointsForComment(user, promotion.getId());
        return saved;
    }

    public List<FanComment> getMovieComments(Long movieId) {
        return fanCommentRepository.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    public List<FanComment> getPromotionComments(Long promotionId) {
        return fanCommentRepository.findByPromotionIdOrderByCreatedAtDesc(promotionId);
    }

    // ──── Follows ────

    @Transactional
    public boolean toggleFollow(User follower, Long targetUserId) {
        if (follower.getId().equals(targetUserId)) {
            return false;
        }

        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        Optional<FanFollow> existing = fanFollowRepository
                .findByFollowerIdAndFollowingId(follower.getId(), targetUserId);

        if (existing.isPresent()) {
            fanFollowRepository.delete(existing.get());
            return false;
        } else {
            fanFollowRepository.save(new FanFollow(follower, targetUser));
            FanActivity activity = new FanActivity();
            activity.setUser(follower);
            activity.setActivityType("FOLLOW");
            fanActivityRepository.save(activity);
            notificationService.notifyNewFollower(follower, targetUser);
            gamificationService.awardPointsForFollow(follower, targetUserId);
            return true;
        }
    }

    public boolean isFollowing(Long followerId, Long followingId) {
        return fanFollowRepository.existsByFollowerIdAndFollowingId(followerId, followingId);
    }

    public long getFollowerCount(Long userId) {
        return fanFollowRepository.countByFollowingId(userId);
    }

    public long getFollowingCount(Long userId) {
        return fanFollowRepository.countByFollowerId(userId);
    }

    public List<FanFollow> getFollowers(Long userId) {
        return fanFollowRepository.findByFollowingIdOrderByFollowedAtDesc(userId);
    }

    public List<FanFollow> getFollowing(Long userId) {
        return fanFollowRepository.findByFollowerIdOrderByFollowedAtDesc(userId);
    }

    // ──── Activity Feed ────

    /**
     * Returns a combined activity feed from users the given user follows,
     * including reviews, comments, favorites, and watchlist additions.
     */
    public List<FanActivity> getActivityFeed(User user) {
        List<Long> followingIds = new ArrayList<>(fanFollowRepository.findFollowingIdsByFollowerId(user.getId()));
        followingIds.add(user.getId());

        List<FanActivity> activities = fanActivityRepository.findByUserIdInOrderByActivityAtDesc(followingIds);
        return activities.stream().limit(50).collect(Collectors.toList());
    }

    /**
     * Returns the global activity feed with the most recent activities across all fans.
     */
    public List<FanActivity> getGlobalActivityFeed() {
        List<FanActivity> all = fanActivityRepository.findAll();
        all.sort(Comparator.comparing(FanActivity::getActivityAt).reversed());
        return all.stream().limit(30).collect(Collectors.toList());
    }

    // ──── Profile ────

    @Transactional
    public User updateProfile(User user, String bio, String favoriteGenres) {
        user.setBio(bio);
        user.setFavoriteGenres(favoriteGenres);
        return userRepository.save(user);
    }

    public Map<String, Object> getProfileStats(Long userId) {
        Map<String, Object> stats = new HashMap<>();
        stats.put("reviewCount", movieReviewRepository.findByUserIdOrderByCreatedAtDesc(userId).size());
        stats.put("followerCount", fanFollowRepository.countByFollowingId(userId));
        stats.put("followingCount", fanFollowRepository.countByFollowerId(userId));
        return stats;
    }

    /**
     * Calculate genre match percentage for a user against a specific genre.
     * Used by SpoilerShieldService for personalized review context.
     */
    public Double calculateGenreMatch(Long userId, String targetGenre) {
        if (targetGenre == null || targetGenre.isEmpty()) {
            return 0.0;
        }

        List<MovieReview> userReviews = movieReviewRepository.findByUserIdOrderByCreatedAtDesc(userId);
        if (userReviews.isEmpty()) {
            return 0.0;
        }

        long matchCount = userReviews.stream()
                .filter(review -> review.getMovie() != null &&
                        review.getMovie().getGenre() != null &&
                        review.getMovie().getGenre().toLowerCase().contains(targetGenre.toLowerCase()))
                .count();

        return (matchCount * 100.0) / userReviews.size();
    }
}
