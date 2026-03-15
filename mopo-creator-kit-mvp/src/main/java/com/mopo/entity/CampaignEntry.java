package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "campaign_entry",
       uniqueConstraints = @UniqueConstraint(columnNames = {"campaign_id", "user_id", "action_type"}))
public class CampaignEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "campaign_id")
    private Campaign campaign;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EntryActionType actionType;

    @Column(nullable = false)
    private Integer entriesEarned;

    private LocalDateTime enteredAt;

    public CampaignEntry() {
        this.enteredAt = LocalDateTime.now();
    }

    public CampaignEntry(Campaign campaign, User user, EntryActionType actionType, int entriesEarned) {
        this.campaign = campaign;
        this.user = user;
        this.actionType = actionType;
        this.entriesEarned = entriesEarned;
        this.enteredAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Campaign getCampaign() { return campaign; }
    public void setCampaign(Campaign campaign) { this.campaign = campaign; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public EntryActionType getActionType() { return actionType; }
    public void setActionType(EntryActionType actionType) { this.actionType = actionType; }

    public Integer getEntriesEarned() { return entriesEarned; }
    public void setEntriesEarned(Integer entriesEarned) { this.entriesEarned = entriesEarned; }

    public LocalDateTime getEnteredAt() { return enteredAt; }
    public void setEnteredAt(LocalDateTime enteredAt) { this.enteredAt = enteredAt; }
}
