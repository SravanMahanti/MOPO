package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** V45 movie_language, PK(movie_id, language_code, role); role original/spoken/dubbed/subtitle. */
@Entity
@Table(name = "movie_language")
@IdClass(MovieLanguage.MovieLanguageId.class)
public class MovieLanguage {
    @Id @Column(name = "movie_id") private Long movieId;
    @Id @Column(name = "language_code") private String languageCode;
    @Id @Column(name = "role") private String role;
    @Column(name = "is_primary", nullable = false) private boolean primary;
    @Column(length = 50) private String source;
    @Column(name = "created_at") private LocalDateTime createdAt;
    public MovieLanguage() {}
    public MovieLanguage(Long movieId, String languageCode, String role) { this.movieId = movieId; this.languageCode = languageCode; this.role = role; this.createdAt = LocalDateTime.now(); }
    public Long getMovieId() { return movieId; } public void setMovieId(Long v) { movieId = v; }
    public String getLanguageCode() { return languageCode; } public void setLanguageCode(String v) { languageCode = v; }
    public String getRole() { return role; } public void setRole(String v) { role = v; }
    public boolean isPrimary() { return primary; } public void setPrimary(boolean v) { primary = v; }
    public String getSource() { return source; } public void setSource(String v) { source = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }

    public static class MovieLanguageId implements java.io.Serializable {
        private Long movieId;
        private String languageCode;
        private String role;
        public MovieLanguageId() {}
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof MovieLanguageId other)) return false;
            return java.util.Objects.equals(movieId, other.movieId) && java.util.Objects.equals(languageCode, other.languageCode) && java.util.Objects.equals(role, other.role);
        }
        @Override public int hashCode() { return java.util.Objects.hash(movieId, languageCode, role); }
    }
}
