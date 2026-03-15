package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
public class Campaign {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(length = 2000)
    private String description;

    @Column(length = 500)
    private String imageUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CampaignType campaignType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CampaignStatus status;

    @Column(length = 500)
    private String prizeDescription;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WinnerSelectionMethod winnerSelectionMethod;

    private Integer winnerCount;

    private Integer maxEntries;

    private String geoRestriction;

    @ManyToOne(optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @ManyToOne
    @JoinColumn(name = "movie_id")
    private Movie movie;

    private LocalDateTime startDate;

    private LocalDateTime endDate;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "campaign", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CampaignEntryAction> entryActions = new ArrayList<>();

    @OneToMany(mappedBy = "campaign")
    private List<CampaignEntry> entries = new ArrayList<>();

    @OneToMany(mappedBy = "campaign")
    private List<CampaignWinner> winners = new ArrayList<>();

    public Campaign() {
        this.status = CampaignStatus.DRAFT;
        this.winnerSelectionMethod = WinnerSelectionMethod.RANDOM_DRAW;
        this.winnerCount = 1;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public boolean isLive() {
        if (status != CampaignStatus.ACTIVE) return false;
        LocalDateTime now = LocalDateTime.now();
        return (startDate == null || !now.isBefore(startDate))
                && (endDate == null || !now.isAfter(endDate));
    }

    public boolean hasEnded() {
        return status == CampaignStatus.ENDED
                || status == CampaignStatus.WINNERS_SELECTED
                || (endDate != null && LocalDateTime.now().isAfter(endDate));
    }

    // Getters and setters

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public CampaignType getCampaignType() { return campaignType; }
    public void setCampaignType(CampaignType campaignType) { this.campaignType = campaignType; }

    public CampaignStatus getStatus() { return status; }
    public void setStatus(CampaignStatus status) { this.status = status; }

    public String getPrizeDescription() { return prizeDescription; }
    public void setPrizeDescription(String prizeDescription) { this.prizeDescription = prizeDescription; }

    public WinnerSelectionMethod getWinnerSelectionMethod() { return winnerSelectionMethod; }
    public void setWinnerSelectionMethod(WinnerSelectionMethod winnerSelectionMethod) { this.winnerSelectionMethod = winnerSelectionMethod; }

    public Integer getWinnerCount() { return winnerCount; }
    public void setWinnerCount(Integer winnerCount) { this.winnerCount = winnerCount; }

    public Integer getMaxEntries() { return maxEntries; }
    public void setMaxEntries(Integer maxEntries) { this.maxEntries = maxEntries; }

    public String getGeoRestriction() { return geoRestriction; }
    public void setGeoRestriction(String geoRestriction) { this.geoRestriction = geoRestriction; }

    public User getCreatedBy() { return createdBy; }
    public void setCreatedBy(User createdBy) { this.createdBy = createdBy; }

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public List<CampaignEntryAction> getEntryActions() { return entryActions; }
    public void setEntryActions(List<CampaignEntryAction> entryActions) { this.entryActions = entryActions; }

    public List<CampaignEntry> getEntries() { return entries; }
    public void setEntries(List<CampaignEntry> entries) { this.entries = entries; }

    public List<CampaignWinner> getWinners() { return winners; }
    public void setWinners(List<CampaignWinner> winners) { this.winners = winners; }
}
