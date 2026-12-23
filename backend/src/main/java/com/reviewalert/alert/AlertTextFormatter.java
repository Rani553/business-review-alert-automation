package com.reviewalert.alert;

/**
 * Builds the plain alert text. There is no Telegram parse mode, so nothing in a name or a review
 * needs escaping.
 */
final class AlertTextFormatter {

    static final int MAX_BODY_CHARS = 1500;
    static final int MAX_NAME_CHARS = 100;
    static final String NO_TEXT = "(no text)";
    static final String NO_SUGGESTION = "No suggestion could be generated this time.";
    static final String UNKNOWN_REVIEWER = "Unknown reviewer";
    private static final String ELLIPSIS = "…";

    private AlertTextFormatter() {
    }

    static String format(AlertMessage message) {
        return "New negative review: " + cutName(message.businessName()) + "\n"
                + "Rating: " + message.starRating() + "/5 by " + reviewerName(message.reviewerName()) + "\n"
                + "\n"
                + "\"" + reviewText(message.reviewText()) + "\"\n"
                + "\n"
                + "Suggested reply:\n"
                + reply(message.suggestedReply());
    }

    private static String reviewerName(String name) {
        return name == null || name.isBlank() ? UNKNOWN_REVIEWER : cutName(name);
    }

    private static String cutName(String name) {
        return name == null ? "" : cut(name.strip(), MAX_NAME_CHARS);
    }

    private static String reviewText(String text) {
        return text == null || text.isBlank() ? NO_TEXT : cut(text.strip(), MAX_BODY_CHARS);
    }

    private static String reply(String reply) {
        return reply == null || reply.isBlank() ? NO_SUGGESTION : cut(reply.strip(), MAX_BODY_CHARS);
    }

    /**
     * Cuts to {@code max} Java characters and adds an ellipsis. Never splits a surrogate pair (an emoji).
     * A copy of {@code ai.TextCut} on purpose: it is merged into one shared helper in M6.
     */
    private static String cut(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        int end = max;
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end) + ELLIPSIS;
    }
}
