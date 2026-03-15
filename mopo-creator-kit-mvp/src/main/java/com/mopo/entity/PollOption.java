package com.mopo.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "poll_option")
public class PollOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "poll_id")
    private MoviePoll poll;

    @Column(nullable = false, length = 300)
    private String optionText;

    private Integer displayOrder;

    @Transient
    private long voteCount;

    @Transient
    private double percentage;

    public PollOption() {
        this.displayOrder = 0;
    }

    public PollOption(MoviePoll poll, String optionText, int displayOrder) {
        this.poll = poll;
        this.optionText = optionText;
        this.displayOrder = displayOrder;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public MoviePoll getPoll() { return poll; }
    public void setPoll(MoviePoll poll) { this.poll = poll; }

    public String getOptionText() { return optionText; }
    public void setOptionText(String optionText) { this.optionText = optionText; }

    public Integer getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(Integer displayOrder) { this.displayOrder = displayOrder; }

    public long getVoteCount() { return voteCount; }
    public void setVoteCount(long voteCount) { this.voteCount = voteCount; }

    public double getPercentage() { return percentage; }
    public void setPercentage(double percentage) { this.percentage = percentage; }
}
