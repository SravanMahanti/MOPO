package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "dmca_authorization")
public class DmcaAuthorization {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = true)
    private Long movieId;

    @Column(length = 500, nullable = true)
    private String movieTitle;

    @Column(nullable = false, length = 500)
    private String copyrightOwnerName;

    @Column(nullable = false, length = 255)
    private String copyrightOwnerEmail;

    @Column(length = 100, nullable = true)
    private String copyrightRegistrationNumber;

    @Column(nullable = false, length = 255)
    private String authorizedAgentName = "MOPO Platform";

    @Column(nullable = false)
    private LocalDateTime authorizationDate = LocalDateTime.now();

    @Column(nullable = true)
    private LocalDateTime expirationDate;

    @Column(nullable = false)
    private Boolean isActive = true;

    @Column(columnDefinition = "TEXT")
    private String digitalSignature;

    @Column(length = 50, nullable = true)
    private String ipAddress;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    // Constructors
    public DmcaAuthorization() {
    }

    public DmcaAuthorization(Long userId, String copyrightOwnerName, String copyrightOwnerEmail) {
        this.userId = userId;
        this.copyrightOwnerName = copyrightOwnerName;
        this.copyrightOwnerEmail = copyrightOwnerEmail;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getCopyrightOwnerName() {
        return copyrightOwnerName;
    }

    public void setCopyrightOwnerName(String copyrightOwnerName) {
        this.copyrightOwnerName = copyrightOwnerName;
    }

    public String getCopyrightOwnerEmail() {
        return copyrightOwnerEmail;
    }

    public void setCopyrightOwnerEmail(String copyrightOwnerEmail) {
        this.copyrightOwnerEmail = copyrightOwnerEmail;
    }

    public String getCopyrightRegistrationNumber() {
        return copyrightRegistrationNumber;
    }

    public void setCopyrightRegistrationNumber(String copyrightRegistrationNumber) {
        this.copyrightRegistrationNumber = copyrightRegistrationNumber;
    }

    public String getAuthorizedAgentName() {
        return authorizedAgentName;
    }

    public void setAuthorizedAgentName(String authorizedAgentName) {
        this.authorizedAgentName = authorizedAgentName;
    }

    public LocalDateTime getAuthorizationDate() {
        return authorizationDate;
    }

    public void setAuthorizationDate(LocalDateTime authorizationDate) {
        this.authorizationDate = authorizationDate;
    }

    public LocalDateTime getExpirationDate() {
        return expirationDate;
    }

    public void setExpirationDate(LocalDateTime expirationDate) {
        this.expirationDate = expirationDate;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public String getDigitalSignature() {
        return digitalSignature;
    }

    public void setDigitalSignature(String digitalSignature) {
        this.digitalSignature = digitalSignature;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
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
