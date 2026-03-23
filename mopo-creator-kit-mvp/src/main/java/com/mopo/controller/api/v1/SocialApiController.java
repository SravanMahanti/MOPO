package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.MovieDto;
import com.mopo.entity.*;
import com.mopo.repository.*;
import com.mopo.service.FanSocialService;
import com.mopo.service.GamificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/social")
@Tag(name = "Social", description = "Social features: follows, favorites, watchlist, profile")
public class SocialApiController {

    private final UserRepository userRepository;
    private final MovieRepository movieRepository;
    private final FanFavoriteRepository fanFavoriteRepository;
    private final FanWatchlistRepository fanWatchlistRepository;
    private final FanActivityRepository fanActivityRepository;
    private final FanSocialService fanSocialService;
    private final GamificationService gamificationService;

    public SocialApiController(UserRepository userRepository,
                               MovieRepository movieRepository,
                               FanFavoriteRepository fanFavoriteRepository,
                               FanWatchlistRepository fanWatchlistRepository,
                               FanActivityRepository fanActivityRepository,
                               FanSocialService fanSocialService,
                               GamificationService gamificationService) {
        this.userRepository = userRepository;
        this.movieRepository = movieRepository;
        this.fanFavoriteRepository = fanFavoriteRepository;
        this.fanWatchlistRepository = fanWatchlistRepository;
        this.fanActivityRepository = fanActivityRepository;
        this.fanSocialService = fanSocialService;
        this.gamificationService = gamificationService;
    }

    @PostMapping("/follow/{userId}")
    @Operation(summary = "Toggle follow/unfollow a user")
    public ResponseEntity<ApiResponse<Map<String, Object>>> toggleFollow(
            @PathVariable Long userId, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            if (user.getId().equals(userId)) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Cannot follow yourself"));
            }

            boolean isFollowing = fanSocialService.toggleFollow(user, userId);
            long followerCount = fanSocialService.getFollowerCount(userId);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("following", isFollowing);
            data.put("followerCount", followerCount);

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to toggle follow: " + e.getMessage()));
        }
    }

    @PostMapping("/movies/{movieId}/favorite")
    @Operation(summary = "Toggle favorite for a movie")
    public ResponseEntity<ApiResponse<Map<String, Object>>> toggleFavorite(
            @PathVariable Long movieId, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            Movie movie = movieRepository.findById(movieId).orElse(null);
            if (movie == null) {
                return ResponseEntity.status(404).body(ApiResponse.error("Movie not found"));
            }

            Optional<FanFavorite> existing = fanFavoriteRepository.findByUserIdAndMovieId(user.getId(), movieId);
            boolean isFavorited;

            if (existing.isPresent()) {
                fanFavoriteRepository.delete(existing.get());
                isFavorited = false;
            } else {
                fanFavoriteRepository.save(new FanFavorite(user, movie));
                fanActivityRepository.save(new FanActivity(user, movie, "FAVORITE"));
                gamificationService.awardPointsForFavorite(user, movieId);
                isFavorited = true;
            }

            long totalFavorites = fanFavoriteRepository.countByUserId(user.getId());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("favorited", isFavorited);
            data.put("totalFavorites", totalFavorites);

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to toggle favorite: " + e.getMessage()));
        }
    }

    @PostMapping("/movies/{movieId}/watchlist")
    @Operation(summary = "Toggle watchlist for a movie")
    public ResponseEntity<ApiResponse<Map<String, Object>>> toggleWatchlist(
            @PathVariable Long movieId, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            Movie movie = movieRepository.findById(movieId).orElse(null);
            if (movie == null) {
                return ResponseEntity.status(404).body(ApiResponse.error("Movie not found"));
            }

            Optional<FanWatchlist> existing = fanWatchlistRepository.findByUserIdAndMovieId(user.getId(), movieId);
            boolean inWatchlist;

            if (existing.isPresent()) {
                fanWatchlistRepository.delete(existing.get());
                inWatchlist = false;
            } else {
                fanWatchlistRepository.save(new FanWatchlist(user, movie));
                fanActivityRepository.save(new FanActivity(user, movie, "WATCHLIST"));
                gamificationService.awardPointsForWatchlist(user, movieId);
                inWatchlist = true;
            }

            long totalWatchlist = fanWatchlistRepository.countByUserId(user.getId());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("inWatchlist", inWatchlist);
            data.put("totalWatchlist", totalWatchlist);

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to toggle watchlist: " + e.getMessage()));
        }
    }

    @GetMapping("/favorites")
    @Operation(summary = "Get current user's favorite movies")
    public ResponseEntity<ApiResponse<List<MovieDto>>> getFavorites(Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            List<FanFavorite> favorites = fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(user.getId());

            List<MovieDto> movieDtos = favorites.stream()
                    .map(f -> {
                        MovieDto dto = MovieDto.from(f.getMovie());
                        dto.setIsFavorited(true);
                        return dto;
                    })
                    .toList();

            return ResponseEntity.ok(ApiResponse.ok(movieDtos));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get favorites: " + e.getMessage()));
        }
    }

    @GetMapping("/watchlist")
    @Operation(summary = "Get current user's watchlist")
    public ResponseEntity<ApiResponse<List<MovieDto>>> getWatchlist(Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            List<FanWatchlist> watchlist = fanWatchlistRepository.findByUserIdOrderByAddedAtDesc(user.getId());

            List<MovieDto> movieDtos = watchlist.stream()
                    .map(w -> {
                        MovieDto dto = MovieDto.from(w.getMovie());
                        dto.setIsInWatchlist(true);
                        return dto;
                    })
                    .toList();

            return ResponseEntity.ok(ApiResponse.ok(movieDtos));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get watchlist: " + e.getMessage()));
        }
    }

    @GetMapping("/feed")
    @Operation(summary = "Get activity feed for the current user")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getFeed(Authentication authentication) {
        try {
            if (authentication == null) {
                return ResponseEntity.ok(ApiResponse.ok(List.of()));
            }
            User user = getRequiredUser(authentication);
            List<FanActivity> activities = fanSocialService.getActivityFeed(user);

            List<Map<String, Object>> feed = activities.stream().map(a -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", a.getId());
                item.put("userId", a.getUser().getId());
                item.put("userName", a.getUser().getName());
                item.put("activityType", a.getActivityType());
                if (a.getMovie() != null) {
                    item.put("movieId", a.getMovie().getId());
                    item.put("movieTitle", a.getMovie().getTitle());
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

    @GetMapping("/my-activity")
    @Operation(summary = "Get current user's own activity history")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMyActivity(Authentication authentication) {
        try {
            if (authentication == null) {
                return ResponseEntity.ok(ApiResponse.ok(List.of()));
            }
            User user = getRequiredUser(authentication);
            List<FanActivity> activities = fanActivityRepository.findByUserIdOrderByActivityAtDesc(user.getId());
            List<Map<String, Object>> result = activities.stream().limit(50).map(a -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", a.getId());
                item.put("type", a.getActivityType());
                item.put("message", a.getActivityType());
                item.put("userName", user.getName());
                if (a.getMovie() != null) {
                    item.put("movieTitle", a.getMovie().getTitle());
                }
                item.put("createdAt", a.getActivityAt() != null ? a.getActivityAt().toString() : null);
                return item;
            }).toList();
            return ResponseEntity.ok(ApiResponse.ok(result));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get activity: " + e.getMessage()));
        }
    }

    @PostMapping("/profile/update")
    @Operation(summary = "Update user profile (bio, favorite genres)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateProfile(
            @RequestBody Map<String, String> request, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            String bio = request.get("bio");
            String favoriteGenres = request.get("favoriteGenres");

            fanSocialService.updateProfile(user, bio, favoriteGenres);

            return ResponseEntity.ok(ApiResponse.ok(Map.of("updated", true), "Profile updated successfully"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to update profile: " + e.getMessage()));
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
