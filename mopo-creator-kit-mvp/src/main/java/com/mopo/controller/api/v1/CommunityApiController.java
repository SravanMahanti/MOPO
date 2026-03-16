package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.*;
import com.mopo.repository.UserRepository;
import com.mopo.service.CommunityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/v1/community")
@Tag(name = "Community", description = "Polls, discussions, and fan theories")
public class CommunityApiController {

    private final CommunityService communityService;
    private final UserRepository userRepository;

    public CommunityApiController(CommunityService communityService,
                                  UserRepository userRepository) {
        this.communityService = communityService;
        this.userRepository = userRepository;
    }

    // ──── Polls ────

    @GetMapping("/polls")
    @Operation(summary = "List active polls")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listPolls(Authentication authentication) {
        try {
            User user = getUser(authentication);
            List<MoviePoll> polls = communityService.getActivePolls();

            List<Map<String, Object>> pollList = polls.stream().map(poll -> {
                MoviePoll enriched = communityService.getPollWithVoteCounts(
                        poll.getId(), user != null ? user.getId() : null);
                return mapPoll(enriched);
            }).toList();

            return ResponseEntity.ok(ApiResponse.ok(pollList));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to list polls: " + e.getMessage()));
        }
    }

    @PostMapping("/polls")
    @Operation(summary = "Create a new poll")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createPoll(
            @RequestBody Map<String, Object> request, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            String question = (String) request.get("question");
            String pollType = (String) request.getOrDefault("pollType", "GENERAL");
            Long movieId = request.get("movieId") != null ? ((Number) request.get("movieId")).longValue() : null;

            @SuppressWarnings("unchecked")
            List<String> options = (List<String>) request.get("options");
            String endsAt = (String) request.get("endsAt");

            if (question == null || question.trim().isEmpty() || options == null || options.size() < 2) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Question and at least 2 options are required"));
            }

            LocalDateTime endsAtDt = null;
            if (endsAt != null && !endsAt.isEmpty()) {
                try { endsAtDt = LocalDateTime.parse(endsAt); } catch (Exception ignored) {}
            }

            MoviePoll poll = communityService.createPoll(user, question.trim(), pollType, movieId, options, endsAtDt);
            return ResponseEntity.ok(ApiResponse.ok(Map.of("pollId", poll.getId()), "Poll created successfully"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to create poll: " + e.getMessage()));
        }
    }

    @PostMapping("/polls/{id}/vote")
    @Operation(summary = "Vote on a poll")
    public ResponseEntity<ApiResponse<Map<String, Object>>> votePoll(
            @PathVariable Long id,
            @RequestBody Map<String, Object> request,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            Long optionId = ((Number) request.get("optionId")).longValue();

            communityService.votePoll(user, id, optionId);
            MoviePoll updatedPoll = communityService.getPollWithVoteCounts(id, user.getId());

            List<Map<String, Object>> results = updatedPoll.getOptions().stream().map(opt -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", opt.getId());
                m.put("optionText", opt.getOptionText());
                m.put("voteCount", opt.getVoteCount());
                m.put("percentage", opt.getPercentage());
                return m;
            }).toList();

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("totalVotes", updatedPoll.getTotalVotes());
            data.put("results", results);
            data.put("votedOptionId", optionId);

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to vote: " + e.getMessage()));
        }
    }

    // ──── Discussions ────

    @GetMapping("/discussions")
    @Operation(summary = "List all discussions")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listDiscussions() {
        try {
            List<DiscussionThread> threads = communityService.getAllDiscussions();
            List<Map<String, Object>> result = threads.stream().map(this::mapDiscussion).toList();
            return ResponseEntity.ok(ApiResponse.ok(result));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to list discussions: " + e.getMessage()));
        }
    }

    @PostMapping("/discussions")
    @Operation(summary = "Create a new discussion thread")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createDiscussion(
            @RequestBody Map<String, Object> request, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            String title = (String) request.get("title");
            String body = (String) request.get("body");
            String category = (String) request.getOrDefault("category", "GENERAL");
            Long movieId = request.get("movieId") != null ? ((Number) request.get("movieId")).longValue() : null;

            if (title == null || title.trim().isEmpty() || body == null || body.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Title and body are required"));
            }

            DiscussionThread thread = communityService.createDiscussion(
                    user, title.trim(), body.trim(), category, movieId);
            return ResponseEntity.ok(ApiResponse.ok(
                    Map.of("threadId", thread.getId()), "Discussion created successfully"));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to create discussion: " + e.getMessage()));
        }
    }

    @PostMapping("/discussions/{id}/reply")
    @Operation(summary = "Add a reply to a discussion")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addReply(
            @PathVariable Long id,
            @RequestBody Map<String, String> request,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            String body = request.get("body");
            if (body == null || body.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Reply text is required"));
            }

            DiscussionReply reply = communityService.addReply(user, id, body.trim());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("replyId", reply.getId());
            data.put("userName", user.getName());
            data.put("body", reply.getBody());
            data.put("createdAt", reply.getCreatedAt().toString());

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to add reply: " + e.getMessage()));
        }
    }

    // ──── Fan Theories ────

    @GetMapping("/theories")
    @Operation(summary = "List all fan theories")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTheories(Authentication authentication) {
        try {
            User user = getUser(authentication);
            List<FanTheory> theories = communityService.getAllTheories();
            if (user != null) {
                communityService.enrichTheoriesWithLikeStatus(theories, user.getId());
            }

            List<Map<String, Object>> result = theories.stream().map(this::mapTheory).toList();
            return ResponseEntity.ok(ApiResponse.ok(result));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to list theories: " + e.getMessage()));
        }
    }

    @PostMapping("/theories")
    @Operation(summary = "Create a new fan theory")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createTheory(
            @RequestBody Map<String, Object> request, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            Long movieId = ((Number) request.get("movieId")).longValue();
            String title = (String) request.get("title");
            String body = (String) request.get("body");
            boolean spoilerWarning = Boolean.TRUE.equals(request.get("spoilerWarning"));

            if (title == null || title.trim().isEmpty() || body == null || body.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Title, body, and movie are required"));
            }

            FanTheory theory = communityService.createTheory(
                    user, movieId, title.trim(), body.trim(), spoilerWarning);
            return ResponseEntity.ok(ApiResponse.ok(
                    Map.of("theoryId", theory.getId()), "Theory created successfully"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to create theory: " + e.getMessage()));
        }
    }

    @PostMapping("/theories/{id}/like")
    @Operation(summary = "Toggle like on a fan theory")
    public ResponseEntity<ApiResponse<Map<String, Object>>> toggleTheoryLike(
            @PathVariable Long id, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            boolean liked = communityService.toggleTheoryLike(user, id);
            FanTheory theory = communityService.getTheoryById(id).orElseThrow();

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("liked", liked);
            data.put("likeCount", theory.getLikeCount());

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to toggle like: " + e.getMessage()));
        }
    }

    // ──── Helpers ────

    private Map<String, Object> mapPoll(MoviePoll poll) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", poll.getId());
        map.put("question", poll.getQuestion());
        map.put("pollType", poll.getPollType());
        map.put("totalVotes", poll.getTotalVotes());
        map.put("userVotedOptionId", poll.getUserVotedOptionId());
        map.put("createdAt", poll.getCreatedAt() != null ? poll.getCreatedAt().toString() : null);
        map.put("endsAt", poll.getEndsAt() != null ? poll.getEndsAt().toString() : null);

        if (poll.getCreator() != null) {
            map.put("creatorName", poll.getCreator().getName());
        }
        if (poll.getMovie() != null) {
            map.put("movieId", poll.getMovie().getId());
            map.put("movieTitle", poll.getMovie().getTitle());
        }

        List<Map<String, Object>> options = poll.getOptions().stream().map(opt -> {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("id", opt.getId());
            o.put("optionText", opt.getOptionText());
            o.put("voteCount", opt.getVoteCount());
            o.put("percentage", opt.getPercentage());
            return o;
        }).toList();
        map.put("options", options);

        return map;
    }

    private Map<String, Object> mapDiscussion(DiscussionThread thread) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", thread.getId());
        map.put("title", thread.getTitle());
        map.put("body", thread.getBody());
        map.put("category", thread.getCategory());
        map.put("replyCount", thread.getReplyCount());
        map.put("isPinned", thread.getIsPinned());
        map.put("isLocked", thread.getIsLocked());
        map.put("createdAt", thread.getCreatedAt() != null ? thread.getCreatedAt().toString() : null);

        if (thread.getCreator() != null) {
            map.put("creatorId", thread.getCreator().getId());
            map.put("creatorName", thread.getCreator().getName());
        }
        if (thread.getMovie() != null) {
            map.put("movieId", thread.getMovie().getId());
            map.put("movieTitle", thread.getMovie().getTitle());
        }
        return map;
    }

    private Map<String, Object> mapTheory(FanTheory theory) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", theory.getId());
        map.put("title", theory.getTitle());
        map.put("body", theory.getBody());
        map.put("spoilerWarning", theory.getSpoilerWarning());
        map.put("likeCount", theory.getLikeCount());
        map.put("likedByCurrentUser", theory.isLikedByCurrentUser());
        map.put("createdAt", theory.getCreatedAt() != null ? theory.getCreatedAt().toString() : null);

        if (theory.getUser() != null) {
            map.put("userId", theory.getUser().getId());
            map.put("userName", theory.getUser().getName());
        }
        if (theory.getMovie() != null) {
            map.put("movieId", theory.getMovie().getId());
            map.put("movieTitle", theory.getMovie().getTitle());
        }
        return map;
    }

    private User getUser(Authentication authentication) {
        if (authentication == null) return null;
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }

    private User getRequiredUser(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Not authenticated");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }
}
