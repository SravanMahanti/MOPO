package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.FanActivity;
import com.mopo.entity.User;
import com.mopo.repository.FanActivityRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.FanSocialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/feed")
@Tag(name = "Feed", description = "Aggregated activity feed")
public class FeedApiController {

    private final UserRepository userRepository;
    private final FanSocialService fanSocialService;

    public FeedApiController(UserRepository userRepository,
                             FanSocialService fanSocialService) {
        this.userRepository = userRepository;
        this.fanSocialService = fanSocialService;
    }

    @GetMapping
    @Operation(summary = "Get aggregated activity feed for the current user")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getFeed(Authentication authentication) {
        try {
            User user = getUser(authentication);
            List<FanActivity> activities;

            if (user != null) {
                activities = fanSocialService.getActivityFeed(user);
            } else {
                activities = fanSocialService.getGlobalActivityFeed();
            }

            List<Map<String, Object>> feed = activities.stream().map(a -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", a.getId());
                item.put("activityType", a.getActivityType());

                if (a.getUser() != null) {
                    item.put("userId", a.getUser().getId());
                    item.put("userName", a.getUser().getName());
                    item.put("userAvatarUrl", a.getUser().getAvatarUrl());
                }
                if (a.getMovie() != null) {
                    item.put("movieId", a.getMovie().getId());
                    item.put("movieTitle", a.getMovie().getTitle());
                    item.put("moviePosterUrl", a.getMovie().getPosterUrl());
                }
                if (a.getPromotion() != null) {
                    item.put("promotionId", a.getPromotion().getId());
                    item.put("promotionTitle", a.getPromotion().getTitle());
                }
                item.put("activityAt", a.getActivityAt() != null ? a.getActivityAt().toString() : null);
                return item;
            }).toList();

            return ResponseEntity.ok(ApiResponse.ok(feed));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get feed: " + e.getMessage()));
        }
    }

    private User getUser(Authentication authentication) {
        if (authentication == null) return null;
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }
}
