package com.reviewalert.business;

import java.util.ArrayList;
import java.util.List;

import com.reviewalert.ai.ReplySuggester;
import com.reviewalert.ai.ReviewAnalysis;
import com.reviewalert.review.ReviewData;

/**
 * A fake {@link ReplySuggester}. Normally it gives severity 8 and a reply naming the reviewer. After
 * {@link #failing()} it answers like the real one does when Groq is down: the star-based fallback.
 */
final class FakeReplySuggester implements ReplySuggester {

    private boolean failing;
    private final List<String> reviewIdsAnalysed = new ArrayList<>();

    FakeReplySuggester failing() {
        this.failing = true;
        return this;
    }

    @Override
    public ReviewAnalysis analyze(String businessName, ReviewData review) {
        reviewIdsAnalysed.add(review.reviewId());
        if (failing) {
            return ReviewAnalysis.fallbackFor(review.starRating());
        }
        return new ReviewAnalysis(8, "Sorry, " + review.reviewerName() + ".", false);
    }

    List<String> reviewIdsAnalysed() {
        return reviewIdsAnalysed;
    }
}
