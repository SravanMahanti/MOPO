package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "content_fingerprint")
public class ContentFingerprint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long movieId;

    @Column(nullable = false, length = 256)
    private String fingerprintHash;

    @Column(nullable = false, length = 50)
    private String fingerprintType = "TITLE_HASH";

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    // Constructors
    public ContentFingerprint() {
    }

    public ContentFingerprint(Long movieId, String fingerprintHash) {
        this.movieId = movieId;
        this.fingerprintHash = fingerprintHash;
    }

    public ContentFingerprint(Long movieId, String fingerprintHash, String fingerprintType) {
        this.movieId = movieId;
        this.fingerprintHash = fingerprintHash;
        this.fingerprintType = fingerprintType;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getMovieId() {
        return movieId;
    }

    public void setMovieId(Long movieId) {
        this.movieId = movieId;
    }

    public String getFingerprintHash() {
        return fingerprintHash;
    }

    public void setFingerprintHash(String fingerprintHash) {
        this.fingerprintHash = fingerprintHash;
    }

    public String getFingerprintType() {
        return fingerprintType;
    }

    public void setFingerprintType(String fingerprintType) {
        this.fingerprintType = fingerprintType;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
