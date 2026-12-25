package com.reviewalert.business;

import java.util.ArrayList;
import java.util.List;

import com.reviewalert.provider.ReviewProvider;
import com.reviewalert.review.ReviewData;

/** A fake {@link ReviewProvider}: answers with a given list, or throws. It remembers what it was asked. */
final class FakeReviewProvider implements ReviewProvider {

    private List<ReviewData> reviews = List.of();
    private RuntimeException failure;
    private final List<String> placeIds = new ArrayList<>();

    FakeReviewProvider returning(List<ReviewData> reviews) {
        this.reviews = reviews;
        this.failure = null;
        return this;
    }

    FakeReviewProvider throwing(RuntimeException failure) {
        this.failure = failure;
        return this;
    }

    @Override
    public List<ReviewData> fetchNewestReviews(String placeId) {
        placeIds.add(placeId);
        if (failure != null) {
            throw failure;
        }
        return reviews;
    }

    List<String> placeIdsAsked() {
        return placeIds;
    }
}
