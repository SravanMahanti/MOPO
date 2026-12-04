package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * A scheduled live moment for a movie: a stream (YouTube/Instagram live),
 * an in-person pre-release / audio / trailer-launch event, or a premiere.
 * MOPO announces it and links out (or embeds the YouTube stream); it never
 * hosts the stream itself. After it ends the producer pastes a replay link,
 * which becomes a MovieContent item on the movie page (P2).
 */
@Entity
@Table(name = "live_event")
public class LiveEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "movie_id")
    private Movie movie;

    @Column(nullable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LiveEventKind kind;

    @Enumerated(EnumType.STRING)
    private LiveEventPlatform platform;

    /** Watch / join link (stream URL, or event page / ticket link for in-person). */
    @Column(length = 1000)
    private String url;

    /** Venue for in-person events (e.g. "Aria University, Milpitas"). Null for streams. */
    @Column(length = 500)
    private String venue;

    private LocalDateTime scheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LiveEventStatus status;

    /** Replay recording URL, set after the event ends. Null until then. */
    @Column(length = 1000)
    private String replayUrl;

    @ManyToOne
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    private LocalDateTime createdAt;

    public LiveEvent() {
        this.status = LiveEventStatus.SCHEDULED;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public LiveEventKind getKind() { return kind; }
    public void setKind(LiveEventKind kind) { this.kind = kind; }

    public LiveEventPlatform getPlatform() { return platform; }
    public void setPlatform(LiveEventPlatform platform) { this.platform = platform; }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }

    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }

    public LiveEventStatus getStatus() { return status; }
    public void setStatus(LiveEventStatus status) { this.status = status; }

    public String getReplayUrl() { return replayUrl; }
    public void setReplayUrl(String replayUrl) { this.replayUrl = replayUrl; }

    public User getCreatedBy() { return createdBy; }
    public void setCreatedBy(User createdBy) { this.createdBy = createdBy; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
