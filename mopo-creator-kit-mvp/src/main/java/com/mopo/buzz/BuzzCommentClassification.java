package com.mopo.buzz;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Classifier output for one sampled comment. Model + prompt version + confidence on every row so gold-set re-runs can compare versions. Low confidence is stored as sentiment=uncertain and excluded from headline shares.
 *
 * <p>Studio buzz MVP (Dec 2026). Foreign keys are plain id columns
 * (DB-level FKs in V48) to keep this package decoupled from the
 * catalog entities being edited by the parallel catalog build.</p>
 */
@Entity
@Table(name = "buzz_comment_classification")
public class BuzzCommentClassification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "comment_sample_id", nullable = false)
    private Long commentSampleId;
    @Column(name = "tracked_movie_id", nullable = false)
    private Long trackedMovieId;
    @Column(name = "sentiment", length = 16, nullable = false)
    private String sentiment;
    @Column(name = "intensity")
    private Double intensity;
    @Column(name = "aspects_csv", length = 500)
    private String aspectsCsv;
    @Column(name = "aspect_sentiments_json", length = 2000)
    private String aspectSentimentsJson;
    @Column(name = "intent", length = 16)
    private String intent;
    @Column(name = "sarcasm", nullable = false)
    private Boolean sarcasm;
    @Column(name = "fan_war", nullable = false)
    private Boolean fanWar;
    @Column(name = "spoiler", nullable = false)
    private Boolean spoiler;
    @Column(name = "abuse", nullable = false)
    private Boolean abuse;
    @Column(name = "relevance", length = 16)
    private String relevance;
    @Column(name = "language", length = 32)
    private String language;
    @Column(name = "confidence")
    private Double confidence;
    @Column(name = "model_name", length = 128, nullable = false)
    private String modelName;
    @Column(name = "prompt_version", length = 32, nullable = false)
    private String promptVersion;
    @Column(name = "classifier_kind", length = 16, nullable = false)
    private String classifierKind;
    @Column(name = "notes", length = 500)
    private String notes;
    @Column(name = "classified_at", nullable = false)
    private LocalDateTime classifiedAt;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public BuzzCommentClassification() {
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getCommentSampleId() { return commentSampleId; }
    public void setCommentSampleId(Long commentSampleId) { this.commentSampleId = commentSampleId; }
    public Long getTrackedMovieId() { return trackedMovieId; }
    public void setTrackedMovieId(Long trackedMovieId) { this.trackedMovieId = trackedMovieId; }
    public String getSentiment() { return sentiment; }
    public void setSentiment(String sentiment) { this.sentiment = sentiment; }
    public Double getIntensity() { return intensity; }
    public void setIntensity(Double intensity) { this.intensity = intensity; }
    public String getAspectsCsv() { return aspectsCsv; }
    public void setAspectsCsv(String aspectsCsv) { this.aspectsCsv = aspectsCsv; }
    public String getAspectSentimentsJson() { return aspectSentimentsJson; }
    public void setAspectSentimentsJson(String aspectSentimentsJson) { this.aspectSentimentsJson = aspectSentimentsJson; }
    public String getIntent() { return intent; }
    public void setIntent(String intent) { this.intent = intent; }
    public Boolean getSarcasm() { return sarcasm; }
    public void setSarcasm(Boolean sarcasm) { this.sarcasm = sarcasm; }
    public Boolean getFanWar() { return fanWar; }
    public void setFanWar(Boolean fanWar) { this.fanWar = fanWar; }
    public Boolean getSpoiler() { return spoiler; }
    public void setSpoiler(Boolean spoiler) { this.spoiler = spoiler; }
    public Boolean getAbuse() { return abuse; }
    public void setAbuse(Boolean abuse) { this.abuse = abuse; }
    public String getRelevance() { return relevance; }
    public void setRelevance(String relevance) { this.relevance = relevance; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public Double getConfidence() { return confidence; }
    public void setConfidence(Double confidence) { this.confidence = confidence; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }
    public String getClassifierKind() { return classifierKind; }
    public void setClassifierKind(String classifierKind) { this.classifierKind = classifierKind; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public LocalDateTime getClassifiedAt() { return classifiedAt; }
    public void setClassifiedAt(LocalDateTime classifiedAt) { this.classifiedAt = classifiedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
