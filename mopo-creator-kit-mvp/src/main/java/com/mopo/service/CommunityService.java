package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class CommunityService {

    private final MoviePollRepository moviePollRepository;
    private final PollOptionRepository pollOptionRepository;
    private final PollVoteRepository pollVoteRepository;
    private final DiscussionThreadRepository discussionThreadRepository;
    private final DiscussionReplyRepository discussionReplyRepository;
    private final FanTheoryRepository fanTheoryRepository;
    private final FanTheoryLikeRepository fanTheoryLikeRepository;
    private final BehindTheScenesRepository behindTheScenesRepository;
    private final MovieRepository movieRepository;

    public CommunityService(MoviePollRepository moviePollRepository,
                            PollOptionRepository pollOptionRepository,
                            PollVoteRepository pollVoteRepository,
                            DiscussionThreadRepository discussionThreadRepository,
                            DiscussionReplyRepository discussionReplyRepository,
                            FanTheoryRepository fanTheoryRepository,
                            FanTheoryLikeRepository fanTheoryLikeRepository,
                            BehindTheScenesRepository behindTheScenesRepository,
                            MovieRepository movieRepository) {
        this.moviePollRepository = moviePollRepository;
        this.pollOptionRepository = pollOptionRepository;
        this.pollVoteRepository = pollVoteRepository;
        this.discussionThreadRepository = discussionThreadRepository;
        this.discussionReplyRepository = discussionReplyRepository;
        this.fanTheoryRepository = fanTheoryRepository;
        this.fanTheoryLikeRepository = fanTheoryLikeRepository;
        this.behindTheScenesRepository = behindTheScenesRepository;
        this.movieRepository = movieRepository;
    }

    // ──── Polls ────

    public List<MoviePoll> getActivePolls() {
        return moviePollRepository.findByIsActiveTrueOrderByCreatedAtDesc();
    }

    public Optional<MoviePoll> getPollById(Long id) {
        return moviePollRepository.findById(id);
    }

    public MoviePoll getPollWithVoteCounts(Long pollId, Long userId) {
        MoviePoll poll = moviePollRepository.findById(pollId)
                .orElseThrow(() -> new IllegalArgumentException("Poll not found"));

        long totalVotes = pollVoteRepository.countByPollId(pollId);
        poll.setTotalVotes(totalVotes);

        for (PollOption option : poll.getOptions()) {
            long count = pollVoteRepository.countByOptionId(option.getId());
            option.setVoteCount(count);
            option.setPercentage(totalVotes > 0 ? Math.round((double) count / totalVotes * 1000.0) / 10.0 : 0);
        }

        if (userId != null) {
            pollVoteRepository.findByPollIdAndUserId(pollId, userId)
                    .ifPresent(vote -> poll.setUserVotedOptionId(vote.getOption().getId()));
        }

        return poll;
    }

    @Transactional
    public MoviePoll createPoll(User creator, String question, String pollType,
                                Long movieId, List<String> optionTexts, LocalDateTime endsAt) {
        MoviePoll poll = new MoviePoll(creator, question, pollType);
        poll.setEndsAt(endsAt);

        if (movieId != null) {
            movieRepository.findById(movieId).ifPresent(poll::setMovie);
        }

        for (int i = 0; i < optionTexts.size(); i++) {
            poll.addOption(optionTexts.get(i).trim(), i);
        }

        return moviePollRepository.save(poll);
    }

    @Transactional
    public PollVote votePoll(User user, Long pollId, Long optionId) {
        MoviePoll poll = moviePollRepository.findById(pollId)
                .orElseThrow(() -> new IllegalArgumentException("Poll not found"));

        if (!poll.canVote()) {
            throw new IllegalStateException("This poll is no longer accepting votes");
        }

        if (pollVoteRepository.existsByPollIdAndUserId(pollId, user.getId())) {
            throw new IllegalStateException("You have already voted on this poll");
        }

        PollOption option = pollOptionRepository.findById(optionId)
                .orElseThrow(() -> new IllegalArgumentException("Option not found"));

        if (!option.getPoll().getId().equals(pollId)) {
            throw new IllegalArgumentException("Option does not belong to this poll");
        }

        return pollVoteRepository.save(new PollVote(poll, option, user));
    }

    public boolean hasUserVoted(Long pollId, Long userId) {
        return pollVoteRepository.existsByPollIdAndUserId(pollId, userId);
    }

    // ──── Discussions ────

    public List<DiscussionThread> getAllDiscussions() {
        return discussionThreadRepository.findByOrderByIsPinnedDescCreatedAtDesc();
    }

    public List<DiscussionThread> getDiscussionsByCategory(String category) {
        return discussionThreadRepository.findByCategoryOrderByCreatedAtDesc(category);
    }

    public Optional<DiscussionThread> getDiscussionById(Long id) {
        return discussionThreadRepository.findById(id);
    }

    @Transactional
    public DiscussionThread createDiscussion(User creator, String title, String body,
                                              String category, Long movieId) {
        DiscussionThread thread = new DiscussionThread(creator, title, body, category);

        if (movieId != null) {
            movieRepository.findById(movieId).ifPresent(thread::setMovie);
        }

        return discussionThreadRepository.save(thread);
    }

    @Transactional
    public DiscussionReply addReply(User user, Long threadId, String body) {
        DiscussionThread thread = discussionThreadRepository.findById(threadId)
                .orElseThrow(() -> new IllegalArgumentException("Discussion not found"));

        if (Boolean.TRUE.equals(thread.getIsLocked())) {
            throw new IllegalStateException("This discussion is locked");
        }

        DiscussionReply reply = new DiscussionReply(thread, user, body);
        reply = discussionReplyRepository.save(reply);

        thread.setReplyCount(thread.getReplyCount() + 1);
        thread.setUpdatedAt(LocalDateTime.now());
        discussionThreadRepository.save(thread);

        return reply;
    }

    public List<DiscussionReply> getDiscussionReplies(Long threadId) {
        return discussionReplyRepository.findByThreadIdOrderByCreatedAtAsc(threadId);
    }

    // ──── Fan Theories ────

    public List<FanTheory> getAllTheories() {
        return fanTheoryRepository.findByOrderByCreatedAtDesc();
    }

    public List<FanTheory> getTopTheories() {
        return fanTheoryRepository.findByOrderByLikeCountDesc();
    }

    public List<FanTheory> getTheoriesForMovie(Long movieId) {
        return fanTheoryRepository.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    public Optional<FanTheory> getTheoryById(Long id) {
        return fanTheoryRepository.findById(id);
    }

    public FanTheory getTheoryWithLikeStatus(Long theoryId, Long userId) {
        FanTheory theory = fanTheoryRepository.findById(theoryId)
                .orElseThrow(() -> new IllegalArgumentException("Theory not found"));

        if (userId != null) {
            theory.setLikedByCurrentUser(fanTheoryLikeRepository.existsByTheoryIdAndUserId(theoryId, userId));
        }

        return theory;
    }

    public void enrichTheoriesWithLikeStatus(List<FanTheory> theories, Long userId) {
        if (userId == null) return;
        for (FanTheory theory : theories) {
            theory.setLikedByCurrentUser(
                    fanTheoryLikeRepository.existsByTheoryIdAndUserId(theory.getId(), userId));
        }
    }

    @Transactional
    public FanTheory createTheory(User user, Long movieId, String title, String body, boolean spoilerWarning) {
        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new IllegalArgumentException("Movie not found"));

        return fanTheoryRepository.save(new FanTheory(user, movie, title, body, spoilerWarning));
    }

    @Transactional
    public boolean toggleTheoryLike(User user, Long theoryId) {
        FanTheory theory = fanTheoryRepository.findById(theoryId)
                .orElseThrow(() -> new IllegalArgumentException("Theory not found"));

        Optional<FanTheoryLike> existing = fanTheoryLikeRepository.findByTheoryIdAndUserId(theoryId, user.getId());

        if (existing.isPresent()) {
            fanTheoryLikeRepository.delete(existing.get());
            theory.setLikeCount(Math.max(0, theory.getLikeCount() - 1));
            fanTheoryRepository.save(theory);
            return false;
        } else {
            fanTheoryLikeRepository.save(new FanTheoryLike(theory, user));
            theory.setLikeCount(theory.getLikeCount() + 1);
            fanTheoryRepository.save(theory);
            return true;
        }
    }

    // ──── Behind the Scenes ────

    public List<BehindTheScenes> getAllBtsContent() {
        return behindTheScenesRepository.findByOrderByCreatedAtDesc();
    }

    public List<BehindTheScenes> getBtsForMovie(Long movieId) {
        return behindTheScenesRepository.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    public Optional<BehindTheScenes> getBtsById(Long id) {
        return behindTheScenesRepository.findById(id);
    }

    public List<BehindTheScenes> getExclusiveBts() {
        return behindTheScenesRepository.findByIsExclusiveTrueOrderByCreatedAtDesc();
    }

    // ──── Stats ────

    public Map<String, Object> getCommunityStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("activePolls", moviePollRepository.countByIsActiveTrue());
        stats.put("totalDiscussions", discussionThreadRepository.count());
        stats.put("totalTheories", fanTheoryRepository.count());
        stats.put("totalBts", behindTheScenesRepository.count());
        return stats;
    }
}
