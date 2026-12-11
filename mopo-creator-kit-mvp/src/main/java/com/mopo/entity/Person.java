package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** V45 person: normalized_name is the string join key (lower-trimmed, as
 *  backfilled); identity resolution via wikidata_qid/tmdb_id when known. */
@Entity
@Table(name = "person")
public class Person {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 255) private String name;
    @Column(name = "normalized_name", nullable = false, length = 255) private String normalizedName;
    @Column(name = "wikidata_qid", length = 32) private String wikidataQid;
    @Column(name = "tmdb_id") private Integer tmdbId;
    @Column(name = "created_at") private LocalDateTime createdAt;
    @Column(name = "updated_at") private LocalDateTime updatedAt;
    public Person() {}
    public Person(String name, String normalizedName) {
        this.name = name; this.normalizedName = normalizedName;
        this.createdAt = LocalDateTime.now(); this.updatedAt = this.createdAt;
    }
    public Long getId() { return id; } public void setId(Long id) { this.id = id; }
    public String getName() { return name; } public void setName(String v) { name = v; }
    public String getNormalizedName() { return normalizedName; } public void setNormalizedName(String v) { normalizedName = v; }
    public String getWikidataQid() { return wikidataQid; } public void setWikidataQid(String v) { wikidataQid = v; }
    public Integer getTmdbId() { return tmdbId; } public void setTmdbId(Integer v) { tmdbId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
