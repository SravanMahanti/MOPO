package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "behind_the_scenes")
public class BehindTheScenes {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "movie_id")
    private Movie movie;

    @ManyToOne(optional = false)
    @JoinColumn(name = "posted_by_id")
    private User postedBy;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 50)
    private String contentType;

    @Column(length = 1000)
    private String contentUrl;

    @Column(length = 1000)
    private String thumbnailUrl;

    private Boolean isExclusive;

    private LocalDateTime createdAt;

    public BehindTheScenes() {
        this.contentType = "ARTICLE";
        this.isExclusive = false;
        this.createdAt = LocalDateTime.now();
    }

    public BehindTheScenes(Movie movie, User postedBy, String title, String description,
                           String contentType, String contentUrl, String thumbnailUrl, boolean isExclusive) {
        this();
        this.movie = movie;
        this.postedBy = postedBy;
        this.title = title;
        this.description = description;
        this.contentType = contentType;
        this.contentUrl = contentUrl;
        this.thumbnailUrl = thumbnailUrl;
        this.isExclusive = isExclusive;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public User getPostedBy() { return postedBy; }
    public void setPostedBy(User postedBy) { this.postedBy = postedBy; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public String getContentUrl() { return contentUrl; }
    public void setContentUrl(String contentUrl) { this.contentUrl = contentUrl; }

    public String getThumbnailUrl() { return thumbnailUrl; }
    public void setThumbnailUrl(String thumbnailUrl) { this.thumbnailUrl = thumbnailUrl; }

    public Boolean getIsExclusive() { return isExclusive; }
    public void setIsExclusive(Boolean isExclusive) { this.isExclusive = isExclusive; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
