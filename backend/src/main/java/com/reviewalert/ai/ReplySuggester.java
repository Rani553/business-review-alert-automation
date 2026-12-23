package com.reviewalert.ai;

import com.reviewalert.review.ReviewData;

/** Gives a severity score and a suggested owner reply for one review. The rest of the app depends only on this interface. */
public interface ReplySuggester {

    /**
     * @return the analysis; a fallback analysis when the AI service fails. Never throws for provider problems.
     */
    ReviewAnalysis analyze(String businessName, ReviewData review);
}
