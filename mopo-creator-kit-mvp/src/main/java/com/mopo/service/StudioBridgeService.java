package com.mopo.service;

import com.mopo.entity.FanSignal;
import com.mopo.entity.StudioBridgePost;
import com.mopo.repository.FanSignalRepository;
import com.mopo.repository.StudioBridgePostRepository;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class StudioBridgeService {

    private final StudioBridgePostRepository postRepository;
    private final FanSignalRepository signalRepository;

    public StudioBridgeService(StudioBridgePostRepository postRepository, FanSignalRepository signalRepository) {
        this.postRepository = postRepository;
        this.signalRepository = signalRepository;
    }

    // ---- Studio Bridge Posts (B2B side) ----

    public StudioBridgePost createPost(Long studioUserId, Long movieId, String title, String content,
                                        String postType, String mediaUrl, boolean isExclusive) {
        StudioBridgePost post = new StudioBridgePost();
        post.setStudioUserId(studioUserId);
        post.setMovieId(movieId);
        post.setTitle(title);
        post.setContent(content);
        post.setPostType(postType);
        post.setMediaUrl(mediaUrl);
        post.setIsExclusive(isExclusive);
        return postRepository.save(post);
    }

    public List<StudioBridgePost> getPostsForMovie(Long movieId) {
        return postRepository.findByMovieIdOrderByIsPinnedDescCreatedAtDesc(movieId);
    }

    public List<StudioBridgePost> getPublicPostsForMovie(Long movieId) {
        return postRepository.findByMovieIdAndIsExclusiveFalseOrderByCreatedAtDesc(movieId);
    }

    public List<StudioBridgePost> getStudioPosts(Long studioUserId) {
        return postRepository.findByStudioUserIdOrderByCreatedAtDesc(studioUserId);
    }

    public Optional<StudioBridgePost> togglePin(Long postId) {
        return postRepository.findById(postId).map(post -> {
            post.setIsPinned(!post.getIsPinned());
            return postRepository.save(post);
        });
    }

    public void deletePost(Long postId) {
        postRepository.deleteById(postId);
    }

    public void incrementViews(Long postId) {
        postRepository.findById(postId).ifPresent(post -> {
            post.setViewsCount(post.getViewsCount() + 1);
            postRepository.save(post);
        });
    }

    public void incrementLikes(Long postId) {
        postRepository.findById(postId).ifPresent(post -> {
            post.setLikesCount(post.getLikesCount() + 1);
            postRepository.save(post);
        });
    }

    // ---- Fan Signals (B2C side) ----

    public FanSignal sendSignal(Long userId, Long movieId, String signalType, String message) {
        // Check if user already sent this signal type
        Optional<FanSignal> existing = signalRepository.findByUserIdAndMovieIdAndSignalType(userId, movieId, signalType);
        if (existing.isPresent()) {
            return existing.get(); // Already signaled
        }

        FanSignal signal = new FanSignal();
        signal.setUserId(userId);
        signal.setMovieId(movieId);
        signal.setSignalType(signalType);
        signal.setMessage(message);
        return signalRepository.save(signal);
    }

    public void removeSignal(Long userId, Long movieId, String signalType) {
        signalRepository.findByUserIdAndMovieIdAndSignalType(userId, movieId, signalType)
            .ifPresent(signalRepository::delete);
    }

    public Map<String, Long> getSignalCountsForMovie(Long movieId) {
        List<Object[]> results = signalRepository.countSignalsByTypeForMovie(movieId);
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("SEQUEL_REQUEST", 0L);
        counts.put("HYPE", 0L);
        counts.put("RECOMMEND", 0L);
        counts.put("MERCHANDISE_INTEREST", 0L);
        for (Object[] row : results) {
            counts.put((String) row[0], (Long) row[1]);
        }
        return counts;
    }

    public List<FanSignal> getSignalsForMovie(Long movieId) {
        return signalRepository.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    public boolean hasUserSignaled(Long userId, Long movieId, String signalType) {
        return signalRepository.existsByUserIdAndMovieIdAndSignalType(userId, movieId, signalType);
    }

    // Studio dashboard: aggregate signals across all movies
    public Map<String, Object> getStudioSignalDashboard(List<Long> movieIds) {
        Map<String, Object> dashboard = new LinkedHashMap<>();
        long totalSignals = 0;
        Map<String, Long> aggregatedSignals = new LinkedHashMap<>();
        aggregatedSignals.put("SEQUEL_REQUEST", 0L);
        aggregatedSignals.put("HYPE", 0L);
        aggregatedSignals.put("RECOMMEND", 0L);
        aggregatedSignals.put("MERCHANDISE_INTEREST", 0L);

        List<Map<String, Object>> movieBreakdown = new ArrayList<>();
        for (Long movieId : movieIds) {
            Map<String, Long> counts = getSignalCountsForMovie(movieId);
            long movieTotal = counts.values().stream().mapToLong(Long::longValue).sum();
            totalSignals += movieTotal;

            for (Map.Entry<String, Long> entry : counts.entrySet()) {
                aggregatedSignals.merge(entry.getKey(), entry.getValue(), Long::sum);
            }

            Map<String, Object> movieData = new LinkedHashMap<>();
            movieData.put("movieId", movieId);
            movieData.put("totalSignals", movieTotal);
            movieData.put("signals", counts);
            movieBreakdown.add(movieData);
        }

        dashboard.put("totalSignals", totalSignals);
        dashboard.put("aggregatedSignals", aggregatedSignals);
        dashboard.put("movieBreakdown", movieBreakdown);
        return dashboard;
    }
}
