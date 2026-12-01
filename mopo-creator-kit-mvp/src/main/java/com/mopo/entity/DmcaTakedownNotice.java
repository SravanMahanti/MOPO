package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "dmca_takedown_notice")
public class DmcaTakedownNotice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = true)
    private Long authorizationId;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long movieId;

    @Column(length = 500, nullable = true)
    private String movieTitle;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String infringingUrl;

    @Column(length = 255, nullable = true)
    private String hostingProvider;

    @Column(length = 255, nullable = true)
    private String hostingProviderEmail;

    @Column(length = 100, nullable = true)
    private String platform;

    @Column(nullable = false, length = 30)
    private String noticeType = "DMCA_USA";

    @Column(nullable = false, length = 30)
    private String status = "DRAFT";

    @Column(columnDefinition = "TEXT", nullable = true)
    private String noticeText;

    @Column(nullable = true)
    private LocalDateTime sentAt;

    @Column(nullable = true)
    private LocalDateTime acknowledgedAt;

    @Column(nullable = true)
    private LocalDateTime removedAt;

    /** HTTP status code observed by the last re-check of the infringing URL (see TakedownRecheckService). */
    @Column(nullable = true)
    private Integer lastRecheckStatusCode;

    /** When the infringing URL was last re-checked. */
    @Column(nullable = true)
    private LocalDateTime lastRecheckedAt;

    @Column(columnDefinition = "TEXT", nullable = true)
    private String responseText;

    @Column(length = 100, nullable = true)
    private String googleRequestId;

    @Column(nullable = false)
    private Integer retryCount = 0;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    // Constructors
    public DmcaTakedownNotice() {
    }

    public DmcaTakedownNotice(Long userId, Long movieId, String infringingUrl) {
        this.userId = userId;
        this.movieId = movieId;
        this.infringingUrl = infringingUrl;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAuthorizationId() {
        return authorizationId;
    }

    public void setAuthorizationId(Long authorizationId) {
        this.authorizationId = authorizationId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getMovieId() {
        return movieId;
    }

    public void setMovieId(Long movieId) {
        this.movieId = movieId;
    }

    public String getMovieTitle() {
        return movieTitle;
    }

    public void setMovieTitle(String movieTitle) {
        this.movieTitle = movieTitle;
    }

    public String getInfringingUrl() {
        return infringingUrl;
    }

    public void setInfringingUrl(String infringingUrl) {
        this.infringingUrl = infringingUrl;
    }

    public String getHostingProvider() {
        return hostingProvider;
    }

    public void setHostingProvider(String hostingProvider) {
        this.hostingProvider = hostingProvider;
    }

    public String getHostingProviderEmail() {
        return hostingProviderEmail;
    }

    public void setHostingProviderEmail(String hostingProviderEmail) {
        this.hostingProviderEmail = hostingProviderEmail;
    }

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public String getNoticeType() {
        return noticeType;
    }

    public void setNoticeType(String noticeType) {
        this.noticeType = noticeType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getNoticeText() {
        return noticeText;
    }

    public void setNoticeText(String noticeText) {
        this.noticeText = noticeText;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public void setSentAt(LocalDateTime sentAt) {
        this.sentAt = sentAt;
    }

    public LocalDateTime getAcknowledgedAt() {
        return acknowledgedAt;
    }

    public void setAcknowledgedAt(LocalDateTime acknowledgedAt) {
        this.acknowledgedAt = acknowledgedAt;
    }

    public LocalDateTime getRemovedAt() {
        return removedAt;
    }

    public void setRemovedAt(LocalDateTime removedAt) {
        this.removedAt = removedAt;
    }

    public Integer getLastRecheckStatusCode() {
        return lastRecheckStatusCode;
    }

    public void setLastRecheckStatusCode(Integer lastRecheckStatusCode) {
        this.lastRecheckStatusCode = lastRecheckStatusCode;
    }

    public LocalDateTime getLastRecheckedAt() {
        return lastRecheckedAt;
    }

    public void setLastRecheckedAt(LocalDateTime lastRecheckedAt) {
        this.lastRecheckedAt = lastRecheckedAt;
    }

    public String getResponseText() {
        return responseText;
    }

    public void setResponseText(String responseText) {
        this.responseText = responseText;
    }

    public String getGoogleRequestId() {
        return googleRequestId;
    }

    public void setGoogleRequestId(String googleRequestId) {
        this.googleRequestId = googleRequestId;
    }

    public Integer getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(Integer retryCount) {
        this.retryCount = retryCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
