package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "campaign_entry")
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

    private LocalDate entryDate;

    @Column(length = 100)
    private String referralCode;

    @ManyToOne
    @JoinColumn(name = "referred_user_id")
    private User referredUser;

    @Column(length = 500)
    private String submissionUrl;

    @Column(length = 2000)
    private String submissionText;

    /** P2b: UGC video link (Reel/Short) — the video stays on its platform, MOPO stores only the link. */
    @Column(length = 500)
    private String videoUrl;

    /** P2b: platform of the video link, e.g. INSTAGRAM | YOUTUBE. */
    @Column(length = 50)
    private String platform;

    /** P2b: challenge hashtag, e.g. #ItluArjunaOn12th. */
    @Column(length = 100)
    private String hashtag;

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

    public LocalDate getEntryDate() { return entryDate; }
    public void setEntryDate(LocalDate entryDate) { this.entryDate = entryDate; }

    public String getReferralCode() { return referralCode; }
    public void setReferralCode(String referralCode) { this.referralCode = referralCode; }

    public User getReferredUser() { return referredUser; }
    public void setReferredUser(User referredUser) { this.referredUser = referredUser; }

    public String getSubmissionUrl() { return submissionUrl; }
    public void setSubmissionUrl(String submissionUrl) { this.submissionUrl = submissionUrl; }

    public String getSubmissionText() { return submissionText; }
    public void setSubmissionText(String submissionText) { this.submissionText = submissionText; }

    public String getVideoUrl() { return videoUrl; }
    public void setVideoUrl(String videoUrl) { this.videoUrl = videoUrl; }

    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }

    public String getHashtag() { return hashtag; }
    public void setHashtag(String hashtag) { this.hashtag = hashtag; }
}
