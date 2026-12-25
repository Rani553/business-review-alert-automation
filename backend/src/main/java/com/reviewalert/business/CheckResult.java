package com.reviewalert.business;

/**
 * The outcome of one business check.
 *
 * @param fetched       reviews the provider returned
 * @param alerted       alert messages that Telegram accepted
 * @param baselineSaved baseline rows actually inserted (a row that was already saved does not count)
 */
public record CheckResult(CheckStatus status, int fetched, int alerted, int baselineSaved) {

    public static CheckResult done(int fetched, int alerted, int baselineSaved) {
        return new CheckResult(CheckStatus.DONE, fetched, alerted, baselineSaved);
    }

    public static CheckResult skippedNoChat() {
        return new CheckResult(CheckStatus.SKIPPED_NO_CHAT, 0, 0, 0);
    }

    public static CheckResult noReviews() {
        return new CheckResult(CheckStatus.NO_REVIEWS, 0, 0, 0);
    }
}
