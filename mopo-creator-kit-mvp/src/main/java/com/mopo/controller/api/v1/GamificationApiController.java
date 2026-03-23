package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.UserDto;
import com.mopo.entity.FanBadge;
import com.mopo.entity.FanReward;
import com.mopo.entity.FanRewardRedemption;
import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import com.mopo.service.GamificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/gamification")
@Tag(name = "Gamification", description = "Points, badges, leaderboard, and rewards")
public class GamificationApiController {

    private final GamificationService gamificationService;
    private final UserRepository userRepository;

    public GamificationApiController(GamificationService gamificationService,
                                     UserRepository userRepository) {
        this.gamificationService = gamificationService;
        this.userRepository = userRepository;
    }

    @GetMapping("/stats")
    @Operation(summary = "Get current user's gamification stats")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStats(Authentication authentication) {
        try {
            if (authentication == null) {
                Map<String, Object> defaults = new LinkedHashMap<>();
                defaults.put("totalPoints", 0);
                defaults.put("fanLevel", "Newcomer");
                defaults.put("loginStreak", 0);
                defaults.put("badges", List.of());
                return ResponseEntity.ok(ApiResponse.ok(defaults));
            }
            User user = getRequiredUser(authentication);
            Map<String, Object> stats = gamificationService.getUserGamificationStats(user);

            List<FanBadge> badges = gamificationService.getUserBadges(user.getId());
            List<Map<String, Object>> badgeList = badges.stream().map(b -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("badgeType", b.getBadgeType());
                m.put("badgeName", b.getBadgeName());
                m.put("description", b.getBadgeDescription());
                m.put("icon", b.getBadgeIcon());
                m.put("earnedAt", b.getEarnedAt() != null ? b.getEarnedAt().toString() : null);
                return m;
            }).toList();

            stats.put("badges", badgeList);
            return ResponseEntity.ok(ApiResponse.ok(stats));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get gamification stats: " + e.getMessage()));
        }
    }

    @GetMapping("/leaderboard")
    @Operation(summary = "Get the fan leaderboard")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getLeaderboard() {
        try {
            List<User> leaders = gamificationService.getLeaderboard();

            List<Map<String, Object>> leaderboard = new ArrayList<>();
            int rank = 1;
            for (User u : leaders) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("rank", rank++);
                entry.put("userId", u.getId());
                entry.put("name", u.getName());
                entry.put("totalPoints", u.getTotalPoints());
                entry.put("fanLevel", u.getFanLevel());
                entry.put("avatarUrl", u.getAvatarUrl());
                leaderboard.add(entry);
            }

            return ResponseEntity.ok(ApiResponse.ok(leaderboard));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get leaderboard: " + e.getMessage()));
        }
    }

    @GetMapping("/rewards/history")
    @Operation(summary = "List current user's reward redemption history")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getRewardHistory(Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            List<FanRewardRedemption> redemptions = gamificationService.getUserRedemptions(user.getId());
            List<Map<String, Object>> rows = redemptions.stream().map(r -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", r.getId());
                m.put("rewardName", r.getReward() != null ? r.getReward().getName() : "");
                m.put("pointsSpent", r.getPointsSpent());
                m.put("status", "REDEEMED");
                m.put("redeemedAt", r.getRedeemedAt() != null ? r.getRedeemedAt().toString() : null);
                return m;
            }).toList();
            return ResponseEntity.ok(ApiResponse.ok(rows));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to list redemption history: " + e.getMessage()));
        }
    }

    @GetMapping("/rewards")
    @Operation(summary = "List available rewards")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getRewards() {
        try {
            List<FanReward> rewards = gamificationService.getAvailableRewards();

            List<Map<String, Object>> rewardList = rewards.stream().map(r -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", r.getId());
                m.put("name", r.getName());
                m.put("description", r.getDescription());
                m.put("pointsCost", r.getPointsCost());
                m.put("rewardType", r.getRewardType());
                m.put("icon", r.getIcon());
                return m;
            }).toList();

            return ResponseEntity.ok(ApiResponse.ok(rewardList));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get rewards: " + e.getMessage()));
        }
    }

    @PostMapping("/rewards/{id}/redeem")
    @Operation(summary = "Redeem a reward using points")
    public ResponseEntity<ApiResponse<Map<String, Object>>> redeemReward(
            @PathVariable Long id, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            FanRewardRedemption redemption = gamificationService.redeemReward(user, id);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("rewardName", redemption.getReward().getName());
            data.put("pointsSpent", redemption.getPointsSpent());
            data.put("remainingPoints", user.getTotalPoints());

            return ResponseEntity.ok(ApiResponse.ok(data, "Reward redeemed successfully"));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to redeem reward: " + e.getMessage()));
        }
    }

    private User getRequiredUser(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Not authenticated");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }
}
