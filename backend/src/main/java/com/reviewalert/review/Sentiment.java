package com.reviewalert.review;

import java.util.Locale;

public enum Sentiment {
    POSITIVE, NEUTRAL, NEGATIVE;

    /** 4 and 5 stars are positive, 3 neutral, 1 and 2 negative. Anything else is rejected. */
    public static Sentiment fromStars(int stars) {
        return switch (stars) {
            case 4, 5 -> POSITIVE;
            case 3 -> NEUTRAL;
            case 1, 2 -> NEGATIVE;
            default -> throw new IllegalArgumentException("Star rating must be 1 to 5, was " + stars);
        };
    }

    /** The spelling used in the database sentiment column: "Positive", "Neutral" or "Negative". */
    public String label() {
        String name = name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}
