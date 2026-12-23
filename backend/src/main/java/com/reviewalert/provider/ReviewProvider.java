package com.reviewalert.provider;

import java.util.List;

import com.reviewalert.review.ReviewData;

/** Source of the newest reviews for one place. The rest of the app depends only on this interface. */
public interface ReviewProvider {

    /**
     * @return the newest reviews, newest first as the provider returns them; empty when there are none
     * @throws ReviewProviderException when the reviews could not be fetched
     */
    List<ReviewData> fetchNewestReviews(String placeId);
}
