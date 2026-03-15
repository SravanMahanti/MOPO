package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "poll_vote", uniqueConstraints = @UniqueConstraint(columnNames = {"poll_id", "user_id"}))
public class PollVote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "poll_id")
    private MoviePoll poll;

    @ManyToOne(optional = false)
    @JoinColumn(name = "option_id")
    private PollOption option;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    private LocalDateTime votedAt;

    public PollVote() {
        this.votedAt = LocalDateTime.now();
    }

    public PollVote(MoviePoll poll, PollOption option, User user) {
        this();
        this.poll = poll;
        this.option = option;
        this.user = user;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public MoviePoll getPoll() { return poll; }
    public void setPoll(MoviePoll poll) { this.poll = poll; }

    public PollOption getOption() { return option; }
    public void setOption(PollOption option) { this.option = option; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public LocalDateTime getVotedAt() { return votedAt; }
    public void setVotedAt(LocalDateTime votedAt) { this.votedAt = votedAt; }
}
