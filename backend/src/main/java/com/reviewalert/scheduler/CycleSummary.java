package com.reviewalert.scheduler;

/**
 * What one cycle did. {@code checked} is a business whose check finished with reviews or without,
 * {@code skipped} is a business without a Telegram chat, {@code failed} is a business whose check threw.
 * {@code alerts} adds up the alerts of the checks that finished.
 */
public record CycleSummary(int businesses, int checked, int alerts, int skipped, int failed) {

    public static CycleSummary empty() {
        return new CycleSummary(0, 0, 0, 0, 0);
    }

    public boolean hadFailures() {
        return failed > 0;
    }

    /** The counts for the log line. Never any review text. */
    public String logText() {
        return "businesses=" + businesses + " checked=" + checked + " alerts=" + alerts
                + " skipped=" + skipped + " failed=" + failed;
    }
}
