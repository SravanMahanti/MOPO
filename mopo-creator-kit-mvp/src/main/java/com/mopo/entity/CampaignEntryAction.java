package com.mopo.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "campaign_entry_action")
public class CampaignEntryAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "campaign_id")
    private Campaign campaign;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EntryActionType actionType;

    @Column(nullable = false)
    private Integer entriesAwarded;

    private Boolean enabled;

    public CampaignEntryAction() {
        this.enabled = true;
    }

    public CampaignEntryAction(Campaign campaign, EntryActionType actionType, int entriesAwarded) {
        this.campaign = campaign;
        this.actionType = actionType;
        this.entriesAwarded = entriesAwarded;
        this.enabled = true;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Campaign getCampaign() { return campaign; }
    public void setCampaign(Campaign campaign) { this.campaign = campaign; }

    public EntryActionType getActionType() { return actionType; }
    public void setActionType(EntryActionType actionType) { this.actionType = actionType; }

    public Integer getEntriesAwarded() { return entriesAwarded; }
    public void setEntriesAwarded(Integer entriesAwarded) { this.entriesAwarded = entriesAwarded; }

    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
}
