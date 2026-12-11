package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** V45 movie_genre, PK(movie_id, genre_id). */
@Entity
@Table(name = "movie_genre")
@IdClass(MovieGenre.MovieGenreId.class)
public class MovieGenre {
    @Id @Column(name = "movie_id") private Long movieId;
    @Id @Column(name = "genre_id") private Long genreId;
    @Column(length = 50) private String source;
    @Column(name = "created_at") private LocalDateTime createdAt;
    public MovieGenre() {}
    public MovieGenre(Long movieId, Long genreId) { this.movieId = movieId; this.genreId = genreId; this.createdAt = LocalDateTime.now(); }
    public Long getMovieId() { return movieId; } public void setMovieId(Long v) { movieId = v; }
    public Long getGenreId() { return genreId; } public void setGenreId(Long v) { genreId = v; }
    public String getSource() { return source; } public void setSource(String v) { source = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }

    public static class MovieGenreId implements java.io.Serializable {
        private Long movieId;
        private Long genreId;
        public MovieGenreId() {}
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof MovieGenreId other)) return false;
            return java.util.Objects.equals(movieId, other.movieId) && java.util.Objects.equals(genreId, other.genreId);
        }
        @Override public int hashCode() { return java.util.Objects.hash(movieId, genreId); }
    }
}
