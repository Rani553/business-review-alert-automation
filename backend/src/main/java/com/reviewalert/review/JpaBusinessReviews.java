package com.reviewalert.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import com.reviewalert.business.BusinessStatus;

/** {@link BusinessReviews} on PostgreSQL. */
@Component
public class JpaBusinessReviews implements BusinessReviews {

    private final OwnerReviewRepository reviews;

    public JpaBusinessReviews(OwnerReviewRepository reviews) {
        this.reviews = reviews;
    }

    @Override
    public ReviewPage page(int ownerId, int businessId, int page, int size) {
        Page<Review> found = reviews.findPageForOwner(ownerId, businessId, BusinessStatus.VISIBLE,
                PageRequest.of(page, size));
        return new ReviewPage(found.getContent().stream().map(JpaBusinessReviews::toItem).toList(), page, size,
                found.getTotalElements(), found.getTotalPages());
    }

    private static ReviewItem toItem(Review review) {
        return new ReviewItem(review.getReviewerName(), review.getStarRating(), review.getReviewText(),
                review.getSentiment(), review.getSeverityScore(), review.getSuggestedReply(),
                Boolean.TRUE.equals(review.getAlerted()), review.getReviewedAt());
    }
}
