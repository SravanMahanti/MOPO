package com.mopo.controller;

import com.mopo.entity.*;
import com.mopo.repository.*;
import com.mopo.service.CommunityService;
import com.mopo.service.FanSocialService;
import com.mopo.service.GamificationService;
import com.mopo.service.NotificationService;
import com.mopo.service.RecommendationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/b2c")
public class B2CController {

    private final PromotionRepository promotionRepository;
    private final UserRepository userRepository;
    private final MovieRepository movieRepository;
    private final FanFavoriteRepository fanFavoriteRepository;
    private final FanWatchlistRepository fanWatchlistRepository;
    private final FanActivityRepository fanActivityRepository;
    private final RecommendationService recommendationService;
    private final FanSocialService fanSocialService;
    private final NotificationService notificationService;
    private final CommunityService communityService;
    private final GamificationService gamificationService;

    public B2CController(PromotionRepository promotionRepository,
                          UserRepository userRepository,
                          MovieRepository movieRepository,
                          FanFavoriteRepository fanFavoriteRepository,
                          FanWatchlistRepository fanWatchlistRepository,
                          FanActivityRepository fanActivityRepository,
                          RecommendationService recommendationService,
                          FanSocialService fanSocialService,
                          NotificationService notificationService,
                          CommunityService communityService,
                          GamificationService gamificationService) {
        this.promotionRepository = promotionRepository;
        this.userRepository = userRepository;
        this.movieRepository = movieRepository;
        this.fanFavoriteRepository = fanFavoriteRepository;
        this.fanWatchlistRepository = fanWatchlistRepository;
        this.fanActivityRepository = fanActivityRepository;
        this.recommendationService = recommendationService;
        this.fanSocialService = fanSocialService;
        this.notificationService = notificationService;
        this.communityService = communityService;
        this.gamificationService = gamificationService;
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("promotions", promotionRepository.findAll());

        TreeSet<String> genres = new TreeSet<>();
        for (String genreStr : movieRepository.findDistinctGenreStrings()) {
            for (String g : genreStr.split(",")) {
                String trimmed = g.trim();
                if (!trimmed.isEmpty()) genres.add(trimmed);
            }
        }
        TreeSet<String> languages = new TreeSet<>();
        for (String langStr : movieRepository.findDistinctLanguageStrings()) {
            for (String l : langStr.split(",")) {
                String trimmed = l.trim();
                if (!trimmed.isEmpty()) languages.add(trimmed);
            }
        }
        model.addAttribute("genres", genres);
        model.addAttribute("languages", languages);

        if (user != null) {
            gamificationService.recordLogin(user);
            model.addAttribute("gamificationStats", gamificationService.getUserGamificationStats(user));
            model.addAttribute("userBadges", gamificationService.getUserBadges(user.getId()));

            List<FanFavorite> favorites = fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(user.getId());
            List<FanWatchlist> watchlist = fanWatchlistRepository.findByUserIdOrderByAddedAtDesc(user.getId());

            model.addAttribute("favorites", favorites);
            model.addAttribute("watchlist", watchlist);
            model.addAttribute("favoriteMovieIds", favorites.stream()
                    .map(f -> f.getMovie().getId()).collect(Collectors.toSet()));
            model.addAttribute("watchlistMovieIds", watchlist.stream()
                    .map(w -> w.getMovie().getId()).collect(Collectors.toSet()));

            List<Movie> recommendations = recommendationService.getRecommendations(user);
            model.addAttribute("recommendations", recommendations);

            Map<Movie, List<Movie>> becauseYouLiked = recommendationService.getBecauseYouLiked(user);
            model.addAttribute("becauseYouLiked", becauseYouLiked);

            List<FanActivity> activityFeed = fanSocialService.getActivityFeed(user);
            model.addAttribute("activityFeed", activityFeed);
        } else {
            model.addAttribute("favorites", List.of());
            model.addAttribute("watchlist", List.of());
            model.addAttribute("favoriteMovieIds", Set.of());
            model.addAttribute("watchlistMovieIds", Set.of());
            model.addAttribute("recommendations", List.of());
            model.addAttribute("becauseYouLiked", Map.of());
            model.addAttribute("activityFeed", List.of());
        }

        return "b2c/dashboard";
    }

    // ──── Movie Discovery API (search, filter, sort, paginate) ────

    @GetMapping("/api/movies")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> searchMovies(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) String language,
            @RequestParam(defaultValue = "popular") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            Authentication authentication) {

        Specification<Movie> spec = MovieSpecifications.withFilters(q, genre, language);

        Sort sortOrder = switch (sort) {
            case "newest" -> Sort.by(Sort.Direction.DESC, "releaseDate");
            case "rating" -> Sort.by(Sort.Direction.DESC, "tmdbRating");
            case "title" -> Sort.by(Sort.Direction.ASC, "title");
            default -> Sort.by(Sort.Direction.DESC, "popularity");
        };

        Pageable pageable = PageRequest.of(page, Math.min(size, 36), sortOrder);
        Page<Movie> moviesPage = movieRepository.findAll(spec, pageable);

        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        Set<Long> favIds = Set.of();
        Set<Long> wlIds = Set.of();
        if (user != null) {
            favIds = fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(user.getId())
                    .stream().map(f -> f.getMovie().getId()).collect(Collectors.toSet());
            wlIds = fanWatchlistRepository.findByUserIdOrderByAddedAtDesc(user.getId())
                    .stream().map(w -> w.getMovie().getId()).collect(Collectors.toSet());
        }

        Set<Long> finalFavIds = favIds;
        Set<Long> finalWlIds = wlIds;

        List<Map<String, Object>> movieList = moviesPage.getContent().stream().map(m -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", m.getId());
            map.put("title", m.getTitle());
            map.put("description", m.getDescription() != null
                    ? (m.getDescription().length() > 120
                        ? m.getDescription().substring(0, 120) + "..."
                        : m.getDescription())
                    : null);
            map.put("posterUrl", m.getPosterUrl());
            map.put("genre", m.getGenre());
            map.put("language", m.getLanguage());
            map.put("director", m.getDirector());
            map.put("tmdbRating", m.getTmdbRating());
            map.put("releaseDate", m.getReleaseDate() != null ? m.getReleaseDate().toString() : null);
            map.put("favorited", finalFavIds.contains(m.getId()));
            map.put("inWatchlist", finalWlIds.contains(m.getId()));
            return map;
        }).toList();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("movies", movieList);
        response.put("page", moviesPage.getNumber());
        response.put("totalPages", moviesPage.getTotalPages());
        response.put("totalElements", moviesPage.getTotalElements());
        response.put("hasNext", moviesPage.hasNext());

        return ResponseEntity.ok(response);
    }

    @GetMapping("/api/movies/autocomplete")
    @ResponseBody
    public ResponseEntity<List<Map<String, Object>>> autocomplete(@RequestParam String q) {
        if (q == null || q.length() < 2) {
            return ResponseEntity.ok(List.of());
        }

        List<Movie> matches = movieRepository.findByTitleContainingIgnoreCase(q);
        List<Map<String, Object>> results = matches.stream()
                .limit(8)
                .map(m -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", m.getId());
                    map.put("title", m.getTitle());
                    map.put("genre", m.getGenre() != null ? m.getGenre() : "");
                    map.put("posterUrl", m.getPosterUrl() != null ? m.getPosterUrl() : "");
                    map.put("year", m.getReleaseDate() != null ? String.valueOf(m.getReleaseDate().getYear()) : "");
                    return map;
                })
                .toList();

        return ResponseEntity.ok(results);
    }

    @GetMapping("/promotions/{id}")
    public String viewPromotion(@PathVariable Long id, Model model, Authentication authentication) {
        Optional<Promotion> promotionOpt = promotionRepository.findById(id);
        if (promotionOpt.isEmpty()) {
            return "redirect:/b2c/dashboard";
        }
        Promotion promotion = promotionOpt.get();
        promotion.incrementViewCount();
        promotionRepository.save(promotion);

        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("promotion", promotion);
        model.addAttribute("comments", fanSocialService.getPromotionComments(id));

        if (user != null) {
            fanActivityRepository.save(new FanActivity(user, promotion, "VIEW_PROMOTION"));
        }

        return "b2c/promotion-details";
    }

    @GetMapping("/movies/{id}")
    public String viewMovie(@PathVariable Long id, Model model, Authentication authentication) {
        Optional<Movie> movieOpt = movieRepository.findById(id);
        if (movieOpt.isEmpty()) {
            return "redirect:/b2c/dashboard";
        }

        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        Movie movie = movieOpt.get();
        model.addAttribute("user", user);
        model.addAttribute("movie", movie);

        List<MovieReview> reviews = fanSocialService.getMovieReviews(id);
        model.addAttribute("reviews", reviews);
        model.addAttribute("reviewCount", reviews.size());
        model.addAttribute("averageRating", fanSocialService.getAverageRating(id));
        model.addAttribute("comments", fanSocialService.getMovieComments(id));

        if (user != null) {
            model.addAttribute("isFavorited", fanFavoriteRepository.existsByUserIdAndMovieId(user.getId(), id));
            model.addAttribute("isInWatchlist", fanWatchlistRepository.existsByUserIdAndMovieId(user.getId(), id));
            model.addAttribute("userReview", fanSocialService.getUserReviewForMovie(user.getId(), id).orElse(null));
            fanActivityRepository.save(new FanActivity(user, movie, "VIEW_MOVIE"));
        }

        return "b2c/movie-detail";
    }

    // ──── Reviews ────

    @PostMapping("/movies/{id}/review")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> submitReview(@PathVariable Long id,
                                                             @RequestParam Integer rating,
                                                             @RequestParam(required = false) String reviewText,
                                                             Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null || rating < 1 || rating > 10) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid request"));
        }

        MovieReview review = fanSocialService.submitReview(user, id, rating, reviewText);
        Double avgRating = fanSocialService.getAverageRating(id);
        long count = fanSocialService.getReviewCount(id);

        return ResponseEntity.ok(Map.of(
                "success", true,
                "reviewId", review.getId(),
                "averageRating", avgRating != null ? avgRating : 0,
                "reviewCount", count
        ));
    }

    // ──── Comments ────

    @PostMapping("/movies/{id}/comment")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> addMovieComment(@PathVariable Long id,
                                                                @RequestParam String commentText,
                                                                Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null || commentText == null || commentText.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid request"));
        }

        FanComment comment = fanSocialService.addMovieComment(user, id, commentText.trim());
        return ResponseEntity.ok(Map.of(
                "success", true,
                "commentId", comment.getId(),
                "userName", user.getName(),
                "userInitial", user.getName().substring(0, 1),
                "commentText", comment.getCommentText(),
                "createdAt", comment.getCreatedAt().toString()
        ));
    }

    @PostMapping("/promotions/{id}/comment")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> addPromotionComment(@PathVariable Long id,
                                                                    @RequestParam String commentText,
                                                                    Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        Promotion promotion = promotionRepository.findById(id).orElse(null);
        if (user == null || promotion == null || commentText == null || commentText.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid request"));
        }

        FanComment comment = fanSocialService.addPromotionComment(user, promotion, commentText.trim());
        return ResponseEntity.ok(Map.of(
                "success", true,
                "commentId", comment.getId(),
                "userName", user.getName(),
                "userInitial", user.getName().substring(0, 1),
                "commentText", comment.getCommentText(),
                "createdAt", comment.getCreatedAt().toString()
        ));
    }

    // ──── Follows ────

    @PostMapping("/fans/{id}/follow")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> toggleFollow(@PathVariable Long id, Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null || user.getId().equals(id)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid request"));
        }

        boolean isFollowing = fanSocialService.toggleFollow(user, id);
        long followerCount = fanSocialService.getFollowerCount(id);

        return ResponseEntity.ok(Map.of(
                "following", isFollowing,
                "followerCount", followerCount
        ));
    }

    // ──── Fan Profile ────

    @GetMapping("/profile")
    public String myProfile(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return "redirect:/b2c/dashboard";
        }
        return buildProfileModel(user, user, model);
    }

    @GetMapping("/fans/{id}")
    public String viewFanProfile(@PathVariable Long id, Authentication authentication, Model model) {
        User currentUser = userRepository.findByEmail(authentication.getName()).orElse(null);
        User profileUser = userRepository.findById(id).orElse(null);

        if (profileUser == null) {
            return "redirect:/b2c/dashboard";
        }

        return buildProfileModel(currentUser, profileUser, model);
    }

    private String buildProfileModel(User currentUser, User profileUser, Model model) {
        model.addAttribute("user", currentUser);
        model.addAttribute("profileUser", profileUser);
        model.addAttribute("isOwnProfile", currentUser != null && currentUser.getId().equals(profileUser.getId()));

        Map<String, Object> stats = fanSocialService.getProfileStats(profileUser.getId());
        model.addAttribute("stats", stats);

        model.addAttribute("reviews", fanSocialService.getUserReviews(profileUser.getId()));
        model.addAttribute("followers", fanSocialService.getFollowers(profileUser.getId()));
        model.addAttribute("following", fanSocialService.getFollowing(profileUser.getId()));

        List<FanFavorite> favorites = fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(profileUser.getId());
        model.addAttribute("favorites", favorites);

        model.addAttribute("gamificationStats", gamificationService.getUserGamificationStats(profileUser));
        model.addAttribute("userBadges", gamificationService.getUserBadges(profileUser.getId()));
        model.addAttribute("pointsHistory", gamificationService.getRecentPointsHistory(profileUser.getId()));

        if (currentUser != null && !currentUser.getId().equals(profileUser.getId())) {
            model.addAttribute("isFollowing", fanSocialService.isFollowing(currentUser.getId(), profileUser.getId()));
        }

        return "b2c/profile";
    }

    @PostMapping("/profile/update")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> updateProfile(@RequestParam(required = false) String bio,
                                                              @RequestParam(required = false) String favoriteGenres,
                                                              Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        fanSocialService.updateProfile(user, bio, favoriteGenres);
        return ResponseEntity.ok(Map.of("success", true));
    }

    // ──── Activity Feed ────

    @GetMapping("/feed")
    public String activityFeed(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);

        if (user != null) {
            model.addAttribute("activityFeed", fanSocialService.getActivityFeed(user));
        } else {
            model.addAttribute("activityFeed", fanSocialService.getGlobalActivityFeed());
        }

        return "b2c/feed";
    }

    // ──── Favorites / Watchlist (existing) ────

    @PostMapping("/movies/{id}/favorite")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> toggleFavorite(@PathVariable Long id, Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        Movie movie = movieRepository.findById(id).orElse(null);

        if (user == null || movie == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid request"));
        }

        Optional<FanFavorite> existing = fanFavoriteRepository.findByUserIdAndMovieId(user.getId(), id);
        boolean isFavorited;

        if (existing.isPresent()) {
            fanFavoriteRepository.delete(existing.get());
            isFavorited = false;
        } else {
            fanFavoriteRepository.save(new FanFavorite(user, movie));
            fanActivityRepository.save(new FanActivity(user, movie, "FAVORITE"));
            gamificationService.awardPointsForFavorite(user, id);
            isFavorited = true;
        }

        long totalFavorites = fanFavoriteRepository.countByUserId(user.getId());
        return ResponseEntity.ok(Map.of(
                "favorited", isFavorited,
                "totalFavorites", totalFavorites
        ));
    }

    @PostMapping("/movies/{id}/watchlist")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> toggleWatchlist(@PathVariable Long id, Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        Movie movie = movieRepository.findById(id).orElse(null);

        if (user == null || movie == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid request"));
        }

        Optional<FanWatchlist> existing = fanWatchlistRepository.findByUserIdAndMovieId(user.getId(), id);
        boolean inWatchlist;

        if (existing.isPresent()) {
            fanWatchlistRepository.delete(existing.get());
            inWatchlist = false;
        } else {
            fanWatchlistRepository.save(new FanWatchlist(user, movie));
            fanActivityRepository.save(new FanActivity(user, movie, "WATCHLIST"));
            gamificationService.awardPointsForWatchlist(user, id);
            inWatchlist = true;
        }

        long totalWatchlist = fanWatchlistRepository.countByUserId(user.getId());
        return ResponseEntity.ok(Map.of(
                "inWatchlist", inWatchlist,
                "totalWatchlist", totalWatchlist
        ));
    }

    @GetMapping("/favorites")
    public String favorites(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);

        if (user != null) {
            model.addAttribute("favorites", fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(user.getId()));
        } else {
            model.addAttribute("favorites", List.of());
        }

        return "b2c/favorites";
    }

    @GetMapping("/watchlist")
    public String watchlist(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);

        if (user != null) {
            model.addAttribute("watchlist", fanWatchlistRepository.findByUserIdOrderByAddedAtDesc(user.getId()));
        } else {
            model.addAttribute("watchlist", List.of());
        }

        return "b2c/watchlist";
    }

    // ──── Notifications ────

    @GetMapping("/notifications")
    public String notificationsPage(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);

        if (user != null) {
            model.addAttribute("notifications", notificationService.getAllNotifications(user.getId()));
            model.addAttribute("unreadCount", notificationService.getUnreadCount(user.getId()));
        } else {
            model.addAttribute("notifications", List.of());
            model.addAttribute("unreadCount", 0L);
        }

        return "b2c/notifications";
    }

    @GetMapping("/api/notifications")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getNotifications(Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        List<Map<String, Object>> notifList = notificationService.getRecentNotifications(user.getId())
                .stream()
                .map(notificationService::toApiMap)
                .toList();

        return ResponseEntity.ok(Map.of(
                "notifications", notifList,
                "unreadCount", notificationService.getUnreadCount(user.getId())
        ));
    }

    @GetMapping("/api/notifications/count")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getUnreadCount(Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.ok(Map.of("unreadCount", 0));
        }
        return ResponseEntity.ok(Map.of("unreadCount", notificationService.getUnreadCount(user.getId())));
    }

    @PostMapping("/api/notifications/{id}/read")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> markNotificationRead(@PathVariable Long id, Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }
        notificationService.markAsRead(id, user.getId());
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PostMapping("/api/notifications/read-all")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> markAllNotificationsRead(Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }
        int count = notificationService.markAllAsRead(user.getId());
        return ResponseEntity.ok(Map.of("success", true, "markedCount", count));
    }

    // ──── Community Hub ────

    @GetMapping("/community")
    public String community(@RequestParam(required = false) String tab,
                            Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("activeTab", tab != null ? tab : "polls");

        List<MoviePoll> polls = communityService.getActivePolls();
        if (user != null) {
            for (MoviePoll poll : polls) {
                poll.setTotalVotes(0);
                for (PollOption opt : poll.getOptions()) {
                    // lightweight: skip per-option counts on listing page
                }
                communityService.getPollWithVoteCounts(poll.getId(), user.getId());
            }
            polls = communityService.getActivePolls();
            for (MoviePoll poll : polls) {
                communityService.getPollWithVoteCounts(poll.getId(), user.getId());
                // re-fetch with vote status
                MoviePoll enriched = communityService.getPollWithVoteCounts(poll.getId(), user.getId());
                poll.setTotalVotes(enriched.getTotalVotes());
                poll.setUserVotedOptionId(enriched.getUserVotedOptionId());
            }
        }
        model.addAttribute("polls", polls);

        model.addAttribute("discussions", communityService.getAllDiscussions());

        List<FanTheory> theories = communityService.getAllTheories();
        if (user != null) {
            communityService.enrichTheoriesWithLikeStatus(theories, user.getId());
        }
        model.addAttribute("theories", theories);

        model.addAttribute("btsContent", communityService.getAllBtsContent());
        model.addAttribute("communityStats", communityService.getCommunityStats());
        model.addAttribute("movies", movieRepository.findAll());

        return "b2c/community";
    }

    // ──── Polls ────

    @GetMapping("/community/polls/{id}")
    public String viewPoll(@PathVariable Long id, Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);

        MoviePoll poll = communityService.getPollWithVoteCounts(id, user != null ? user.getId() : null);
        model.addAttribute("poll", poll);

        return "b2c/poll-detail";
    }

    @PostMapping("/community/polls")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> createPoll(@RequestParam String question,
                                                           @RequestParam String pollType,
                                                           @RequestParam(required = false) Long movieId,
                                                           @RequestParam List<String> options,
                                                           @RequestParam(required = false) String endsAt,
                                                           Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null || question == null || question.trim().isEmpty() || options == null || options.size() < 2) {
            return ResponseEntity.badRequest().body(Map.of("error", "Question and at least 2 options required"));
        }

        LocalDateTime endsAtDt = null;
        if (endsAt != null && !endsAt.isEmpty()) {
            try {
                endsAtDt = LocalDateTime.parse(endsAt);
            } catch (Exception ignored) {}
        }

        MoviePoll poll = communityService.createPoll(user, question.trim(), pollType, movieId, options, endsAtDt);
        return ResponseEntity.ok(Map.of("success", true, "pollId", poll.getId()));
    }

    @PostMapping("/community/polls/{id}/vote")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> votePoll(@PathVariable Long id,
                                                         @RequestParam Long optionId,
                                                         Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        try {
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

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "totalVotes", updatedPoll.getTotalVotes(),
                    "results", results,
                    "votedOptionId", optionId
            ));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ──── Discussions ────

    @GetMapping("/community/discussions/{id}")
    public String viewDiscussion(@PathVariable Long id, Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);

        Optional<DiscussionThread> threadOpt = communityService.getDiscussionById(id);
        if (threadOpt.isEmpty()) {
            return "redirect:/b2c/community?tab=discussions";
        }

        model.addAttribute("thread", threadOpt.get());
        model.addAttribute("replies", communityService.getDiscussionReplies(id));

        return "b2c/discussion-detail";
    }

    @PostMapping("/community/discussions")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> createDiscussion(@RequestParam String title,
                                                                  @RequestParam String body,
                                                                  @RequestParam(defaultValue = "GENERAL") String category,
                                                                  @RequestParam(required = false) Long movieId,
                                                                  Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null || title == null || title.trim().isEmpty() || body == null || body.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Title and body are required"));
        }

        DiscussionThread thread = communityService.createDiscussion(user, title.trim(), body.trim(), category, movieId);
        return ResponseEntity.ok(Map.of("success", true, "threadId", thread.getId()));
    }

    @PostMapping("/community/discussions/{id}/reply")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> addDiscussionReply(@PathVariable Long id,
                                                                    @RequestParam String body,
                                                                    Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null || body == null || body.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Reply text is required"));
        }

        try {
            DiscussionReply reply = communityService.addReply(user, id, body.trim());
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "replyId", reply.getId(),
                    "userName", user.getName(),
                    "userInitial", user.getName().substring(0, 1),
                    "body", reply.getBody(),
                    "createdAt", reply.getCreatedAt().toString()
            ));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ──── Fan Theories ────

    @GetMapping("/community/theories/{id}")
    public String viewTheory(@PathVariable Long id, Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);

        FanTheory theory = communityService.getTheoryWithLikeStatus(id, user != null ? user.getId() : null);
        model.addAttribute("theory", theory);

        return "b2c/theory-detail";
    }

    @PostMapping("/community/theories")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> createTheory(@RequestParam Long movieId,
                                                              @RequestParam String title,
                                                              @RequestParam String body,
                                                              @RequestParam(defaultValue = "false") boolean spoilerWarning,
                                                              Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null || title == null || title.trim().isEmpty() || body == null || body.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Title, body and movie are required"));
        }

        try {
            FanTheory theory = communityService.createTheory(user, movieId, title.trim(), body.trim(), spoilerWarning);
            return ResponseEntity.ok(Map.of("success", true, "theoryId", theory.getId()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/community/theories/{id}/like")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> toggleTheoryLike(@PathVariable Long id, Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        try {
            boolean liked = communityService.toggleTheoryLike(user, id);
            FanTheory theory = communityService.getTheoryById(id).orElseThrow();
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "liked", liked,
                    "likeCount", theory.getLikeCount()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ──── Gamification: Leaderboard ────

    @GetMapping("/leaderboard")
    public String leaderboard(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("leaderboard", gamificationService.getLeaderboard());
        model.addAttribute("allBadges", GamificationService.getAllBadgeDefinitions());

        if (user != null) {
            model.addAttribute("gamificationStats", gamificationService.getUserGamificationStats(user));
            List<FanBadge> badges = gamificationService.getUserBadges(user.getId());
            model.addAttribute("userBadges", badges);
            model.addAttribute("earnedBadgeTypes", badges.stream()
                    .map(FanBadge::getBadgeType).collect(Collectors.toSet()));
        } else {
            model.addAttribute("earnedBadgeTypes", Set.of());
        }

        return "b2c/leaderboard";
    }

    // ──── Gamification: Rewards ────

    @GetMapping("/rewards")
    public String rewards(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("rewards", gamificationService.getAvailableRewards());

        if (user != null) {
            model.addAttribute("gamificationStats", gamificationService.getUserGamificationStats(user));
            model.addAttribute("userBadges", gamificationService.getUserBadges(user.getId()));
            model.addAttribute("redemptions", gamificationService.getUserRedemptions(user.getId()));
        }

        return "b2c/rewards";
    }

    @PostMapping("/rewards/{id}/redeem")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> redeemReward(@PathVariable Long id, Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        try {
            FanRewardRedemption redemption = gamificationService.redeemReward(user, id);
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "rewardName", redemption.getReward().getName(),
                    "pointsSpent", redemption.getPointsSpent(),
                    "remainingPoints", user.getTotalPoints()
            ));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/api/gamification/stats")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getGamificationStats(Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.ok(Map.of("totalPoints", 0, "fanLevel", "Newcomer"));
        }
        return ResponseEntity.ok(gamificationService.getUserGamificationStats(user));
    }
}
