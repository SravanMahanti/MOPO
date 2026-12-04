package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Single-use magic link for a verified actor (P1c). MOPO sends the link to
 * the actor's verified contact (manager email / verified social DM); the
 * link opens the minimal "Post a promotion" page already tied to their
 * verified identity — no signup, no password, no dashboard. The token is
 * random, single-use, and expires after 7 days. The token value is returned
 * in the admin API response only and is never written to files or chat.
 */
@Entity
@Table(name = "actor_magic_link")
public class ActorMagicLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String token;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private boolean used = false;

    private LocalDateTime createdAt;

    public ActorMagicLink() {
        this.token = UUID.randomUUID().toString();
        this.createdAt = LocalDateTime.now();
    }

    public ActorMagicLink(User user, LocalDateTime expiresAt) {
        this();
        this.user = user;
        this.expiresAt = expiresAt;
    }

    /** True when the link may still be used: unused and not expired. */
    public boolean isValid() {
        return !used && expiresAt != null && LocalDateTime.now().isBefore(expiresAt);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }

    public boolean isUsed() { return used; }
    public void setUsed(boolean used) { this.used = used; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
