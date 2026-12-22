package com.capstone.fraudcase.persistence;

import com.capstone.fraudcase.domain.Enums.Disposition;
import com.capstone.fraudcase.domain.Enums.Route;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

@Entity
@Immutable
@Table(name = "human_review")
public class HumanReviewEntity {

    @Id
    private String reviewId;
    private String caseId;
    private String recommendationId;
    private String reviewer;
    @Enumerated(EnumType.STRING)
    private Disposition disposition;
    @Enumerated(EnumType.STRING)
    private Route recommendedRoute;
    @Enumerated(EnumType.STRING)
    private Route finalRoute;
    private String reason;
    private String notes;
    private Instant reviewedAt;

    protected HumanReviewEntity() {
    }

    public HumanReviewEntity(String reviewId, String caseId, String recommendationId, String reviewer,
                             Disposition disposition, Route recommendedRoute, Route finalRoute, String reason,
                             String notes, Instant reviewedAt) {
        this.reviewId = reviewId;
        this.caseId = caseId;
        this.recommendationId = recommendationId;
        this.reviewer = reviewer;
        this.disposition = disposition;
        this.recommendedRoute = recommendedRoute;
        this.finalRoute = finalRoute;
        this.reason = reason;
        this.notes = notes;
        this.reviewedAt = reviewedAt;
    }

    public String getReviewId() { return reviewId; }
    public String getCaseId() { return caseId; }
    public String getRecommendationId() { return recommendationId; }
    public String getReviewer() { return reviewer; }
    public Disposition getDisposition() { return disposition; }
    public Route getRecommendedRoute() { return recommendedRoute; }
    public Route getFinalRoute() { return finalRoute; }
    public String getReason() { return reason; }
    public String getNotes() { return notes; }
    public Instant getReviewedAt() { return reviewedAt; }
}
