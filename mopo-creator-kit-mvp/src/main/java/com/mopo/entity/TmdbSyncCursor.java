package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Persisted cursor for the TMDB {@code /movie/changes} delta sync.
 *
 * <p>Single-row table (id is always {@link #SINGLETON_ID}). {@code lastChangeDate}
 * is the start date of the change window currently being synced and
 * {@code lastPage} is the last page of that window fully processed. The
 * cursor is written only after a page succeeds, so a crash or a failed page
 * resumes mid-stream instead of skipping changes. Once a window is fully
 * processed, {@code lastChangeDate} advances to the window's end date and
 * {@code lastPage} resets to 0.</p>
 */
@Entity
@Table(name = "tmdb_sync_cursor")
public class TmdbSyncCursor {

    public static final Long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    @Column(nullable = true)
    private LocalDate lastChangeDate;

    @Column(nullable = false)
    private int lastPage = 0;

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public TmdbSyncCursor() {
    }

    public TmdbSyncCursor(LocalDate lastChangeDate, int lastPage) {
        this.lastChangeDate = lastChangeDate;
        this.lastPage = lastPage;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDate getLastChangeDate() {
        return lastChangeDate;
    }

    public void setLastChangeDate(LocalDate lastChangeDate) {
        this.lastChangeDate = lastChangeDate;
    }

    public int getLastPage() {
        return lastPage;
    }

    public void setLastPage(int lastPage) {
        this.lastPage = lastPage;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
