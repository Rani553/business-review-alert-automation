package com.reviewalert.ai;

/**
 * The result of analysing one review. {@code suggestedReply} is null when {@code fallback} is true,
 * meaning the severity was worked out from the stars because the AI answer was not usable.
 */
public record ReviewAnalysis(int severityScore, String suggestedReply, boolean fallback) {

    /**
     * Severity from stars alone: 1 gives 9, 2 gives 7, 3 gives 5, 4 or 5 gives 1. Ratings outside 1 to 5
     * do not throw: 1 or less counts as 1 star, 4 or more counts as 4 stars.
     */
    public static ReviewAnalysis fallbackFor(int stars) {
        return new ReviewAnalysis(severityFromStars(stars), null, true);
    }

    private static int severityFromStars(int stars) {
        if (stars <= 1) {
            return 9;
        }
        return switch (stars) {
            case 2 -> 7;
            case 3 -> 5;
            default -> 1;
        };
    }
}
