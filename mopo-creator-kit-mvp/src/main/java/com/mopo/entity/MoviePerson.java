package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** V45 movie_person, PK(movie_id, person_id, role); role director/cast/... (V45 backfill used 'actor' for cast). */
@Entity
@Table(name = "movie_person")
@IdClass(MoviePerson.MoviePersonId.class)
public class MoviePerson {
    @Id @Column(name = "movie_id") private Long movieId;
    @Id @Column(name = "person_id") private Long personId;
    @Id @Column(name = "role") private String role;
    @Column(name = "billing_order") private Integer billingOrder;
    @Column(name = "character_name", length = 255) private String characterName;
    @Column(length = 50) private String source;
    @Column(name = "created_at") private LocalDateTime createdAt;
    public MoviePerson() {}
    public MoviePerson(Long movieId, Long personId, String role) { this.movieId = movieId; this.personId = personId; this.role = role; this.createdAt = LocalDateTime.now(); }
    public Long getMovieId() { return movieId; } public void setMovieId(Long v) { movieId = v; }
    public Long getPersonId() { return personId; } public void setPersonId(Long v) { personId = v; }
    public String getRole() { return role; } public void setRole(String v) { role = v; }
    public Integer getBillingOrder() { return billingOrder; } public void setBillingOrder(Integer v) { billingOrder = v; }
    public String getCharacterName() { return characterName; } public void setCharacterName(String v) { characterName = v; }
    public String getSource() { return source; } public void setSource(String v) { source = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }

    public static class MoviePersonId implements java.io.Serializable {
        private Long movieId;
        private Long personId;
        private String role;
        public MoviePersonId() {}
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof MoviePersonId other)) return false;
            return java.util.Objects.equals(movieId, other.movieId) && java.util.Objects.equals(personId, other.personId) && java.util.Objects.equals(role, other.role);
        }
        @Override public int hashCode() { return java.util.Objects.hash(movieId, personId, role); }
    }
}
