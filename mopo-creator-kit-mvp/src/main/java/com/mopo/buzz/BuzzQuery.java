package com.mopo.buzz;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One studio-confirmed search query in a tracked movie's query pack.
 *
 * <p>Studio buzz MVP (Dec 2026). Foreign keys are plain id columns
 * (DB-level FKs in V48) to keep this package decoupled from the
 * catalog entities being edited by the parallel catalog build.</p>
 */
@Entity
@Table(name = "buzz_query")
public class BuzzQuery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tracked_movie_id", nullable = false)
    private Long trackedMovieId;
    @Column(name = "query_text", length = 500, nullable = false)
    private String queryText;
    @Column(name = "query_kind", length = 32, nullable = false)
    private String queryKind;
    @Column(name = "active", nullable = false)
    private Boolean active;
    @Column(name = "last_run_at")
    private LocalDateTime lastRunAt;
    @Column(name = "last_result_count")
    private Integer lastResultCount;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public BuzzQuery() {
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTrackedMovieId() { return trackedMovieId; }
    public void setTrackedMovieId(Long trackedMovieId) { this.trackedMovieId = trackedMovieId; }
    public String getQueryText() { return queryText; }
    public void setQueryText(String queryText) { this.queryText = queryText; }
    public String getQueryKind() { return queryKind; }
    public void setQueryKind(String queryKind) { this.queryKind = queryKind; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public LocalDateTime getLastRunAt() { return lastRunAt; }
    public void setLastRunAt(LocalDateTime lastRunAt) { this.lastRunAt = lastRunAt; }
    public Integer getLastResultCount() { return lastResultCount; }
    public void setLastResultCount(Integer lastResultCount) { this.lastResultCount = lastResultCount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
