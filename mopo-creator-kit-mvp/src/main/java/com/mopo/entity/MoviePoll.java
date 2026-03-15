package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "movie_poll")
public class MoviePoll {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "creator_id")
    private User creator;

    @ManyToOne
    @JoinColumn(name = "movie_id")
    private Movie movie;

    @Column(nullable = false, length = 500)
    private String question;

    @Column(length = 50)
    private String pollType;

    private Boolean isActive;

    private LocalDateTime endsAt;

    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "poll", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    private List<PollOption> options = new ArrayList<>();

    @Transient
    private long totalVotes;

    @Transient
    private Long userVotedOptionId;

    public MoviePoll() {
        this.isActive = true;
        this.pollType = "OPINION";
        this.createdAt = LocalDateTime.now();
    }

    public MoviePoll(User creator, String question, String pollType) {
        this();
        this.creator = creator;
        this.question = question;
        this.pollType = pollType;
    }

    public void addOption(String optionText, int order) {
        PollOption option = new PollOption(this, optionText, order);
        this.options.add(option);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getCreator() { return creator; }
    public void setCreator(User creator) { this.creator = creator; }

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }

    public String getPollType() { return pollType; }
    public void setPollType(String pollType) { this.pollType = pollType; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }

    public LocalDateTime getEndsAt() { return endsAt; }
    public void setEndsAt(LocalDateTime endsAt) { this.endsAt = endsAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public List<PollOption> getOptions() { return options; }
    public void setOptions(List<PollOption> options) { this.options = options; }

    public long getTotalVotes() { return totalVotes; }
    public void setTotalVotes(long totalVotes) { this.totalVotes = totalVotes; }

    public Long getUserVotedOptionId() { return userVotedOptionId; }
    public void setUserVotedOptionId(Long userVotedOptionId) { this.userVotedOptionId = userVotedOptionId; }

    public boolean isExpired() {
        return endsAt != null && LocalDateTime.now().isAfter(endsAt);
    }

    public boolean canVote() {
        return Boolean.TRUE.equals(isActive) && !isExpired();
    }
}
