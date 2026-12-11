package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** V45 genre, UNIQUE(name). */
@Entity
@Table(name = "genre", uniqueConstraints = @UniqueConstraint(name = "uk_genre_name", columnNames = {"name"}))
public class Genre {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 100) private String name;
    @Column(name = "created_at") private LocalDateTime createdAt;
    public Genre() {}
    public Genre(String name) { this.name = name; this.createdAt = LocalDateTime.now(); }
    public Long getId() { return id; } public void setId(Long id) { this.id = id; }
    public String getName() { return name; } public void setName(String v) { name = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
