package com.reviewalert.review;

import java.time.Instant;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "reviews")
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "business_id")
    private Integer businessId;

    /** The Google review id. Unique together with business_id. */
    @Column(name = "review_id")
    private String reviewId;

    @Column(name = "reviewer_name")
    private String reviewerName;

    @Column(name = "review_text", nullable = false)
    private String reviewText;

    @Column(name = "star_rating")
    private Integer starRating;

    private String sentiment;

    @Column(name = "severity_score")
    private Integer severityScore;

    @Column(name = "suggested_reply")
    private String suggestedReply;

    private Boolean alerted;

    /** The date of the review itself (timestamptz). Null for rows saved before V2. */
    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    /** Stored as timestamp without time zone; the value is UTC (hibernate.jdbc.time_zone=UTC). */
    @Column(name = "created_at", insertable = false, updatable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant createdAt;

    protected Review() {
    }

    public Review(Integer businessId, String reviewId, String reviewerName, String reviewText, Integer starRating) {
        this.businessId = businessId;
        this.reviewId = reviewId;
        this.reviewerName = reviewerName;
        this.reviewText = reviewText;
        this.starRating = starRating;
        this.alerted = false;
    }

    public Integer getId() {
        return id;
    }

    public Integer getBusinessId() {
        return businessId;
    }

    public String getReviewId() {
        return reviewId;
    }

    public String getReviewerName() {
        return reviewerName;
    }

    public String getReviewText() {
        return reviewText;
    }

    public Integer getStarRating() {
        return starRating;
    }

    public String getSentiment() {
        return sentiment;
    }

    public Integer getSeverityScore() {
        return severityScore;
    }

    public String getSuggestedReply() {
        return suggestedReply;
    }

    public Boolean getAlerted() {
        return alerted;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
