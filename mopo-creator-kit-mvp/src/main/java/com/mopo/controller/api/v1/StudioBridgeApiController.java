package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.FanSignal;
import com.mopo.entity.StudioBridgePost;
import com.mopo.entity.User;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.StudioBridgeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/studio-bridge")
@Tag(name = "Studio Bridge", description = "Two-way communication between studios and fans")
public class StudioBridgeApiController {

    private final StudioBridgeService bridgeService;
    private final UserRepository userRepository;
    private final MovieRepository movieRepository;

    public StudioBridgeApiController(StudioBridgeService bridgeService, UserRepository userRepository, MovieRepository movieRepository) {
        this.bridgeService = bridgeService;
        this.userRepository = userRepository;
        this.movieRepository = movieRepository;
    }

    // ---- B2B: Studio Posts ----

    @PostMapping("/posts")
    @Operation(summary = "Create studio bridge post", description = "Studio creates a post visible to fans (BTS, poll, preview, announcement)")
    public ResponseEntity<ApiResponse<StudioBridgePost>> createPost(
            Authentication auth,
            @RequestBody Map<String, Object> body) {
        User user = userRepository.findByEmail(auth.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).build();

        Long movieId = Long.valueOf(body.get("movieId").toString());
        String title = (String) body.get("title");
        String content = (String) body.get("content");
        String postType = (String) body.getOrDefault("postType", "ANNOUNCEMENT");
        String mediaUrl = (String) body.get("mediaUrl");
        boolean isExclusive = Boolean.TRUE.equals(body.get("isExclusive"));

        StudioBridgePost post = bridgeService.createPost(user.getId(), movieId, title, content, postType, mediaUrl, isExclusive);
        return ResponseEntity.ok(ApiResponse.ok(post));
    }

    @GetMapping("/posts/movie/{movieId}")
    @Operation(summary = "Get studio posts for a movie", description = "Returns all bridge posts for a specific movie")
    public ResponseEntity<ApiResponse<List<StudioBridgePost>>> getPostsForMovie(@PathVariable Long movieId) {
        return ResponseEntity.ok(ApiResponse.ok(bridgeService.getPostsForMovie(movieId)));
    }

    @GetMapping("/posts/my")
    @Operation(summary = "Get my studio posts", description = "Returns all posts created by the authenticated studio user")
    public ResponseEntity<ApiResponse<List<StudioBridgePost>>> getMyPosts(Authentication auth) {
        User user = userRepository.findByEmail(auth.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).build();
        return ResponseEntity.ok(ApiResponse.ok(bridgeService.getStudioPosts(user.getId())));
    }

    @PostMapping("/posts/{postId}/pin")
    @Operation(summary = "Toggle pin on a post")
    public ResponseEntity<ApiResponse<StudioBridgePost>> togglePin(@PathVariable Long postId) {
        return bridgeService.togglePin(postId)
            .map(post -> ResponseEntity.ok(ApiResponse.ok(post)))
            .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/posts/{postId}")
    @Operation(summary = "Delete a studio bridge post")
    public ResponseEntity<ApiResponse<String>> deletePost(@PathVariable Long postId) {
        bridgeService.deletePost(postId);
        return ResponseEntity.ok(ApiResponse.ok("Post deleted"));
    }

    @PostMapping("/posts/{postId}/view")
    @Operation(summary = "Increment view count on a post")
    public ResponseEntity<ApiResponse<String>> viewPost(@PathVariable Long postId) {
        bridgeService.incrementViews(postId);
        return ResponseEntity.ok(ApiResponse.ok("View recorded"));
    }

    @PostMapping("/posts/{postId}/like")
    @Operation(summary = "Like a studio bridge post")
    public ResponseEntity<ApiResponse<String>> likePost(@PathVariable Long postId) {
        bridgeService.incrementLikes(postId);
        return ResponseEntity.ok(ApiResponse.ok("Like recorded"));
    }

    // ---- B2C: Fan Signals ----

    @PostMapping("/signals")
    @Operation(summary = "Send a fan signal", description = "Fan sends a signal (SEQUEL_REQUEST, HYPE, RECOMMEND, MERCHANDISE_INTEREST) for a movie")
    public ResponseEntity<ApiResponse<FanSignal>> sendSignal(
            Authentication auth,
            @RequestBody Map<String, Object> body) {
        User user = userRepository.findByEmail(auth.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).build();

        Long movieId = Long.valueOf(body.get("movieId").toString());
        String signalType = (String) body.get("signalType");
        String message = (String) body.get("message");

        FanSignal signal = bridgeService.sendSignal(user.getId(), movieId, signalType, message);
        return ResponseEntity.ok(ApiResponse.ok(signal));
    }

    @DeleteMapping("/signals/{movieId}/{signalType}")
    @Operation(summary = "Remove a fan signal")
    public ResponseEntity<ApiResponse<String>> removeSignal(
            Authentication auth,
            @PathVariable Long movieId,
            @PathVariable String signalType) {
        User user = userRepository.findByEmail(auth.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).build();

        bridgeService.removeSignal(user.getId(), movieId, signalType);
        return ResponseEntity.ok(ApiResponse.ok("Signal removed"));
    }

    @GetMapping("/signals/movie/{movieId}")
    @Operation(summary = "Get signal counts for a movie", description = "Returns aggregated signal counts by type")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getSignalCounts(@PathVariable Long movieId) {
        return ResponseEntity.ok(ApiResponse.ok(bridgeService.getSignalCountsForMovie(movieId)));
    }

    @GetMapping("/signals/movie/{movieId}/check/{signalType}")
    @Operation(summary = "Check if user has signaled", description = "Check if the current user has sent a specific signal type")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> checkSignal(
            Authentication auth,
            @PathVariable Long movieId,
            @PathVariable String signalType) {
        User user = userRepository.findByEmail(auth.getName()).orElse(null);
        if (user == null) return ResponseEntity.status(401).build();

        boolean hasSignaled = bridgeService.hasUserSignaled(user.getId(), movieId, signalType);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("hasSignaled", hasSignaled)));
    }

    // ---- B2C: Public posts for fans ----

    @GetMapping("/fan/posts/movie/{movieId}")
    @Operation(summary = "Get public bridge posts for fans", description = "Returns non-exclusive posts for a movie visible to all fans")
    public ResponseEntity<ApiResponse<List<StudioBridgePost>>> getFanPosts(@PathVariable Long movieId) {
        return ResponseEntity.ok(ApiResponse.ok(bridgeService.getPublicPostsForMovie(movieId)));
    }

    // ---- B2B: Fan Signal Dashboard ----

    @PostMapping("/signals/dashboard")
    @Operation(summary = "Get studio signal dashboard", description = "Aggregated fan signals across multiple movies for studio dashboard")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSignalDashboard(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<Number> movieIds = (List<Number>) body.get("movieIds");
        if (movieIds == null || movieIds.isEmpty()) {
            // Get all movies and show signals
            List<Long> allIds = movieRepository.findAll().stream().map(m -> m.getId()).toList();
            return ResponseEntity.ok(ApiResponse.ok(bridgeService.getStudioSignalDashboard(allIds)));
        }
        List<Long> ids = movieIds.stream().map(Number::longValue).toList();
        return ResponseEntity.ok(ApiResponse.ok(bridgeService.getStudioSignalDashboard(ids)));
    }
}
