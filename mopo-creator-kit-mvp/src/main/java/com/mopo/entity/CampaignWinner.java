package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "campaign_winner",
       uniqueConstraints = @UniqueConstraint(columnNames = {"campaign_id", "user_id"}))
public class CampaignWinner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "campaign_id")
    private Campaign campaign;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    private Integer totalEntries;

    private Integer rank;

    private LocalDateTime selectedAt;

    public CampaignWinner() {
        this.selectedAt = LocalDateTime.now();
    }

    public CampaignWinner(Campaign campaign, User user, int totalEntries, int rank) {
        this.campaign = campaign;
        this.user = user;
        this.totalEntries = totalEntries;
        this.rank = rank;
        this.selectedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Campaign getCampaign() { return campaign; }
    public void setCampaign(Campaign campaign) { this.campaign = campaign; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Integer getTotalEntries() { return totalEntries; }
    public void setTotalEntries(Integer totalEntries) { this.totalEntries = totalEntries; }

    public Integer getRank() { return rank; }
    public void setRank(Integer rank) { this.rank = rank; }

    public LocalDateTime getSelectedAt() { return selectedAt; }
    public void setSelectedAt(LocalDateTime selectedAt) { this.selectedAt = selectedAt; }
}
