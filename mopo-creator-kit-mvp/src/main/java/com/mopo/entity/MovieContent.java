package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One promotion content item on a movie page (P2 "Videos & interviews"):
 * a trailer, teaser, interview, song, BTS clip, TV appearance, event
 * recording, or Instagram post/Reel. The media itself lives on YouTube or
 * Instagram — MOPO stores only the link and embeds it; it never hosts,
 * re-streams, or re-uploads video.
 *
 * <p>Items posted by a verified actor through the magic-link page carry
 * {@code verifiedActor = true} and show the "Verified actor" badge.</p>
 */
@Entity
@Table(name = "movie_content")
public class MovieContent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "movie_id")
    private Movie movie;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MovieContentType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MovieContentPlatform platform;

    @Column(nullable = false)
    private String title;

    /** Video/post URL: YouTube watch/share link, or instagram.com/p|reel|tv link. */
    @Column(nullable = false, length = 1000)
    private String url;

    /** Channel / show name the content came from (e.g. "Sithara Entertainments", "Jabardasth"). */
    @Column(length = 500)
    private String source;

    /** Duration in seconds, when known. Null means unknown — never invented. */
    private Integer durationSeconds;

    @ManyToOne
    @JoinColumn(name = "added_by_id")
    private User addedBy;

    /** True when posted by a verified actor (magic-link page); shows the badge. */
    @Column(nullable = false)
    private boolean verifiedActor = false;

    private LocalDateTime createdAt;

    public MovieContent() {
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public MovieContentType getType() { return type; }
    public void setType(MovieContentType type) { this.type = type; }

    public MovieContentPlatform getPlatform() { return platform; }
    public void setPlatform(MovieContentPlatform platform) { this.platform = platform; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public Integer getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }

    public User getAddedBy() { return addedBy; }
    public void setAddedBy(User addedBy) { this.addedBy = addedBy; }

    public boolean isVerifiedActor() { return verifiedActor; }
    public void setVerifiedActor(boolean verifiedActor) { this.verifiedActor = verifiedActor; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
