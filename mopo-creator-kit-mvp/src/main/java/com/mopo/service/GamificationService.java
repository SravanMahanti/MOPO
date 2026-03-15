package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class GamificationService {

    private static final Logger log = LoggerFactory.getLogger(GamificationService.class);

    // Point values per action
    public static final int POINTS_REVIEW = 10;
    public static final int POINTS_COMMENT = 5;
    public static final int POINTS_FAVORITE = 3;
    public static final int POINTS_WATCHLIST = 2;
    public static final int POINTS_FOLLOW = 5;
    public static final int POINTS_DAILY_LOGIN = 5;

    private final UserRepository userRepository;
    private final FanBadgeRepository fanBadgeRepository;
    private final FanPointsLedgerRepository fanPointsLedgerRepository;
    private final FanRewardRepository fanRewardRepository;
    private final FanRewardRedemptionRepository fanRewardRedemptionRepository;
    private final MovieReviewRepository movieReviewRepository;
    private final FanCommentRepository fanCommentRepository;
    private final FanFollowRepository fanFollowRepository;
    private final FanFavoriteRepository fanFavoriteRepository;

    public GamificationService(UserRepository userRepository,
                                FanBadgeRepository fanBadgeRepository,
                                FanPointsLedgerRepository fanPointsLedgerRepository,
                                FanRewardRepository fanRewardRepository,
                                FanRewardRedemptionRepository fanRewardRedemptionRepository,
                                MovieReviewRepository movieReviewRepository,
                                FanCommentRepository fanCommentRepository,
                                FanFollowRepository fanFollowRepository,
                                FanFavoriteRepository fanFavoriteRepository) {
        this.userRepository = userRepository;
        this.fanBadgeRepository = fanBadgeRepository;
        this.fanPointsLedgerRepository = fanPointsLedgerRepository;
        this.fanRewardRepository = fanRewardRepository;
        this.fanRewardRedemptionRepository = fanRewardRedemptionRepository;
        this.movieReviewRepository = movieReviewRepository;
        this.fanCommentRepository = fanCommentRepository;
        this.fanFollowRepository = fanFollowRepository;
        this.fanFavoriteRepository = fanFavoriteRepository;
    }

    // ──── Points ────

    @Transactional
    public void awardPoints(User user, int points, String reason, String activityType, Long referenceId) {
        fanPointsLedgerRepository.save(new FanPointsLedger(user, points, reason, activityType, referenceId));

        int newTotal = user.getTotalPoints() + points;
        user.setTotalPoints(newTotal);
        user.setFanLevel(calculateLevel(newTotal));
        userRepository.save(user);

        log.debug("Awarded {} points to user {} for {}", points, user.getId(), reason);
    }

    @Transactional
    public void awardPointsForReview(User user, Long movieId) {
        awardPoints(user, POINTS_REVIEW, "Wrote a movie review", "REVIEW", movieId);
        checkAndAwardBadges(user);
    }

    @Transactional
    public void awardPointsForComment(User user, Long referenceId) {
        awardPoints(user, POINTS_COMMENT, "Posted a comment", "COMMENT", referenceId);
        checkAndAwardBadges(user);
    }

    @Transactional
    public void awardPointsForFavorite(User user, Long movieId) {
        awardPoints(user, POINTS_FAVORITE, "Favorited a movie", "FAVORITE", movieId);
        checkAndAwardBadges(user);
    }

    @Transactional
    public void awardPointsForWatchlist(User user, Long movieId) {
        awardPoints(user, POINTS_WATCHLIST, "Added to watchlist", "WATCHLIST", movieId);
        checkAndAwardBadges(user);
    }

    @Transactional
    public void awardPointsForFollow(User user, Long targetUserId) {
        awardPoints(user, POINTS_FOLLOW, "Followed a fan", "FOLLOW", targetUserId);
        checkAndAwardBadges(user);
    }

    // ──── Login Streak ────

    @Transactional
    public void recordLogin(User user) {
        LocalDate today = LocalDate.now();
        LocalDate lastLogin = user.getLastLoginDate();

        if (lastLogin != null && lastLogin.equals(today)) {
            return;
        }

        if (lastLogin != null && lastLogin.equals(today.minusDays(1))) {
            user.setLoginStreak(user.getLoginStreak() + 1);
        } else {
            user.setLoginStreak(1);
        }

        user.setLastLoginDate(today);
        awardPoints(user, POINTS_DAILY_LOGIN, "Daily login bonus", "LOGIN", null);

        checkAndAwardBadges(user);
    }

    // ──── Badges ────

    @Transactional
    public void checkAndAwardBadges(User user) {
        Long userId = user.getId();

        long reviewCount = movieReviewRepository.findByUserIdOrderByCreatedAtDesc(userId).size();
        long commentCount = fanCommentRepository.findByUserIdOrderByCreatedAtDesc(userId).size();
        long followCount = fanFollowRepository.countByFollowerId(userId);
        long favoriteCount = fanFavoriteRepository.countByUserId(userId);
        int totalPoints = user.getTotalPoints();
        int loginStreak = user.getLoginStreak();

        // Review badges
        tryAwardBadge(user, "FIRST_REVIEW", "First Review",
                "Write your first movie review", "fa-pen-fancy", reviewCount >= 1);
        tryAwardBadge(user, "MOVIE_BUFF", "Movie Buff",
                "Write 10 movie reviews", "fa-film", reviewCount >= 10);
        tryAwardBadge(user, "CRITIC", "Critic",
                "Write 25 movie reviews", "fa-scroll", reviewCount >= 25);

        // Comment badges
        tryAwardBadge(user, "COMMENTATOR", "Commentator",
                "Post 10 comments", "fa-comments", commentCount >= 10);

        // Social badges
        tryAwardBadge(user, "SOCIAL_BUTTERFLY", "Social Butterfly",
                "Follow 5 fans", "fa-user-friends", followCount >= 5);

        // Favorite badges
        tryAwardBadge(user, "CINEPHILE", "Cinephile",
                "Favorite 10 movies", "fa-heart", favoriteCount >= 10);
        tryAwardBadge(user, "SUPER_CINEPHILE", "Super Cinephile",
                "Favorite 50 movies", "fa-crown", favoriteCount >= 50);

        // Points milestones
        tryAwardBadge(user, "CENTURY_CLUB", "Century Club",
                "Earn 100 points", "fa-trophy", totalPoints >= 100);
        tryAwardBadge(user, "RISING_STAR", "Rising Star",
                "Earn 500 points", "fa-star", totalPoints >= 500);
        tryAwardBadge(user, "SUPERSTAR", "Superstar",
                "Earn 1,000 points", "fa-medal", totalPoints >= 1000);

        // Streak badges
        tryAwardBadge(user, "LOYAL_FAN", "Loyal Fan",
                "Log in 7 days in a row", "fa-fire", loginStreak >= 7);
        tryAwardBadge(user, "DEDICATED_FAN", "Dedicated Fan",
                "Log in 30 days in a row", "fa-gem", loginStreak >= 30);
    }

    private void tryAwardBadge(User user, String badgeType, String badgeName,
                                String description, String icon, boolean conditionMet) {
        if (conditionMet && !fanBadgeRepository.existsByUserIdAndBadgeType(user.getId(), badgeType)) {
            fanBadgeRepository.save(new FanBadge(user, badgeType, badgeName, description, icon));
            log.info("Badge '{}' awarded to user {}", badgeName, user.getId());
        }
    }

    // ──── Levels ────

    public static String calculateLevel(int totalPoints) {
        if (totalPoints >= 2500) return "Legend";
        if (totalPoints >= 1000) return "Movie Star";
        if (totalPoints >= 500) return "Cinephile";
        if (totalPoints >= 200) return "Film Enthusiast";
        if (totalPoints >= 50) return "Movie Buff";
        return "Newcomer";
    }

    public static int getNextLevelThreshold(int totalPoints) {
        if (totalPoints >= 2500) return 2500;
        if (totalPoints >= 1000) return 2500;
        if (totalPoints >= 500) return 1000;
        if (totalPoints >= 200) return 500;
        if (totalPoints >= 50) return 200;
        return 50;
    }

    public static String getNextLevel(int totalPoints) {
        if (totalPoints >= 2500) return "Legend";
        if (totalPoints >= 1000) return "Legend";
        if (totalPoints >= 500) return "Movie Star";
        if (totalPoints >= 200) return "Cinephile";
        if (totalPoints >= 50) return "Film Enthusiast";
        return "Movie Buff";
    }

    // ──── Leaderboard ────

    public List<User> getLeaderboard() {
        return userRepository.findTop20ByRoleOrderByTotalPointsDesc(UserRole.B2C_USER);
    }

    // ──── User Gamification Stats ────

    public Map<String, Object> getUserGamificationStats(User user) {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalPoints", user.getTotalPoints());
        stats.put("fanLevel", user.getFanLevel());
        stats.put("loginStreak", user.getLoginStreak());
        stats.put("badgeCount", fanBadgeRepository.countByUserId(user.getId()));
        stats.put("nextLevel", getNextLevel(user.getTotalPoints()));
        stats.put("nextLevelThreshold", getNextLevelThreshold(user.getTotalPoints()));

        int currentThreshold = getCurrentLevelThreshold(user.getTotalPoints());
        int nextThreshold = getNextLevelThreshold(user.getTotalPoints());
        int progress = 0;
        if (nextThreshold > currentThreshold) {
            progress = (int) (((double) (user.getTotalPoints() - currentThreshold) / (nextThreshold - currentThreshold)) * 100);
        } else {
            progress = 100;
        }
        stats.put("levelProgress", Math.min(progress, 100));

        return stats;
    }

    private static int getCurrentLevelThreshold(int totalPoints) {
        if (totalPoints >= 2500) return 2500;
        if (totalPoints >= 1000) return 1000;
        if (totalPoints >= 500) return 500;
        if (totalPoints >= 200) return 200;
        if (totalPoints >= 50) return 50;
        return 0;
    }

    public List<FanBadge> getUserBadges(Long userId) {
        return fanBadgeRepository.findByUserIdOrderByEarnedAtDesc(userId);
    }

    public List<FanPointsLedger> getRecentPointsHistory(Long userId) {
        return fanPointsLedgerRepository.findTop20ByUserIdOrderByCreatedAtDesc(userId);
    }

    // ──── Rewards ────

    public List<FanReward> getAvailableRewards() {
        return fanRewardRepository.findByActiveTrueOrderByPointsCostAsc();
    }

    public List<FanRewardRedemption> getUserRedemptions(Long userId) {
        return fanRewardRedemptionRepository.findByUserIdOrderByRedeemedAtDesc(userId);
    }

    @Transactional
    public FanRewardRedemption redeemReward(User user, Long rewardId) {
        FanReward reward = fanRewardRepository.findById(rewardId)
                .orElseThrow(() -> new IllegalArgumentException("Reward not found"));

        if (!Boolean.TRUE.equals(reward.getActive())) {
            throw new IllegalStateException("Reward is no longer available");
        }

        if (user.getTotalPoints() < reward.getPointsCost()) {
            throw new IllegalStateException("Not enough points");
        }

        // Deduct points
        int newTotal = user.getTotalPoints() - reward.getPointsCost();
        user.setTotalPoints(newTotal);
        user.setFanLevel(calculateLevel(newTotal));
        userRepository.save(user);

        // Record the deduction in ledger
        fanPointsLedgerRepository.save(new FanPointsLedger(
                user, -reward.getPointsCost(), "Redeemed: " + reward.getName(), "REDEMPTION", rewardId));

        // Create redemption record
        FanRewardRedemption redemption = new FanRewardRedemption(user, reward, reward.getPointsCost());
        return fanRewardRedemptionRepository.save(redemption);
    }

    // ──── Badge Definitions (for display on rewards/info pages) ────

    public static List<Map<String, String>> getAllBadgeDefinitions() {
        List<Map<String, String>> badges = new ArrayList<>();
        badges.add(badgeDef("FIRST_REVIEW", "First Review", "Write your first movie review", "fa-pen-fancy"));
        badges.add(badgeDef("MOVIE_BUFF", "Movie Buff", "Write 10 movie reviews", "fa-film"));
        badges.add(badgeDef("CRITIC", "Critic", "Write 25 movie reviews", "fa-scroll"));
        badges.add(badgeDef("COMMENTATOR", "Commentator", "Post 10 comments", "fa-comments"));
        badges.add(badgeDef("SOCIAL_BUTTERFLY", "Social Butterfly", "Follow 5 fans", "fa-user-friends"));
        badges.add(badgeDef("CINEPHILE", "Cinephile", "Favorite 10 movies", "fa-heart"));
        badges.add(badgeDef("SUPER_CINEPHILE", "Super Cinephile", "Favorite 50 movies", "fa-crown"));
        badges.add(badgeDef("CENTURY_CLUB", "Century Club", "Earn 100 points", "fa-trophy"));
        badges.add(badgeDef("RISING_STAR", "Rising Star", "Earn 500 points", "fa-star"));
        badges.add(badgeDef("SUPERSTAR", "Superstar", "Earn 1,000 points", "fa-medal"));
        badges.add(badgeDef("LOYAL_FAN", "Loyal Fan", "Log in 7 days in a row", "fa-fire"));
        badges.add(badgeDef("DEDICATED_FAN", "Dedicated Fan", "Log in 30 days in a row", "fa-gem"));
        return badges;
    }

    private static Map<String, String> badgeDef(String type, String name, String desc, String icon) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("type", type);
        m.put("name", name);
        m.put("description", desc);
        m.put("icon", icon);
        return m;
    }
}
