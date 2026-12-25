package com.reviewalert.business;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.reviewalert.ai.ReplySuggester;
import com.reviewalert.ai.ReviewAnalysis;
import com.reviewalert.alert.AlertDeliveryException;
import com.reviewalert.alert.AlertMessage;
import com.reviewalert.alert.AlertSender;
import com.reviewalert.provider.ReviewProvider;
import com.reviewalert.review.FilterResult;
import com.reviewalert.review.NewReview;
import com.reviewalert.review.ReviewData;
import com.reviewalert.review.ReviewFilter;
import com.reviewalert.review.ReviewStore;
import com.reviewalert.review.Sentiment;

/**
 * Checks one business: fetch its newest reviews, decide which ones alert, send the alerts and save
 * the reviews.
 *
 * <p>There is deliberately no transaction around a check. Groq and Telegram calls can take many
 * seconds, and every save is its own short transaction in the {@link ReviewStore}, so no database
 * connection is held while waiting for them.
 */
@Service
public class BusinessCheckService {

    private static final Logger log = LoggerFactory.getLogger(BusinessCheckService.class);
    private static final int SAVE_ATTEMPTS = 2;
    /** The status in the log line when an alert failed. It is not a {@link CheckStatus}: the check throws instead. */
    private static final String ALERT_FAILED = "ALERT_FAILED";

    private final ReviewProvider provider;
    private final ReviewStore store;
    private final ReplySuggester suggester;
    private final AlertSender sender;
    private final ReviewFilter filter = new ReviewFilter();

    public BusinessCheckService(ReviewProvider provider, ReviewStore store, ReplySuggester suggester,
            AlertSender sender) {
        this.provider = provider;
        this.store = store;
        this.suggester = suggester;
        this.sender = sender;
    }

    /**
     * @throws com.reviewalert.provider.ReviewProviderException when the reviews could not be fetched
     * @throws AlertDeliveryException when an alert was not delivered, after everything that could be saved was saved
     */
    public CheckResult check(Business business) {
        if (!hasChat(business)) {
            return logged(business, CheckResult.skippedNoChat());
        }
        List<ReviewData> fetched = provider.fetchNewestReviews(business.getPlaceId());
        if (fetched.isEmpty()) {
            return logged(business, CheckResult.noReviews());
        }
        int businessId = business.getId();
        FilterResult plan = filter.apply(fetched, store.savedReviewIds(businessId), business.getCreatedAt());

        AlertRun alerts = sendAlerts(business, plan.toAlert());
        if (alerts.failure() != null) {
            // Decision 22: the baseline is saved only when every alert of the run succeeded.
            logLine(businessId, ALERT_FAILED, fetched.size(), alerts.sent(), 0);
            throw alerts.failure();
        }
        int baselineSaved = saveBaseline(businessId, plan.toBaseline());
        return logged(business, CheckResult.done(fetched.size(), alerts.sent(), baselineSaved));
    }

    /** Sends the alerts newest first and stops at the first one that Telegram does not accept. */
    private AlertRun sendAlerts(Business business, List<ReviewData> toAlert) {
        int sent = 0;
        for (ReviewData review : toAlert) {
            ReviewAnalysis analysis = suggester.analyze(business.getBusinessName(), review);
            try {
                sender.send(business.getTelegramChatId(), toMessage(business, review, analysis));
            } catch (AlertDeliveryException e) {
                return new AlertRun(sent, e);
            }
            sent++;
            saveAfterAlert(alertedRow(business.getId(), review, analysis));
        }
        return new AlertRun(sent, null);
    }

    /**
     * The alert is already out, so a failed save is tried once more. If that fails too, the error is
     * logged and the check goes on: the review will alert again on the next run (decision 24). The
     * log has no exception message, because a database error can quote the review text.
     */
    private void saveAfterAlert(NewReview row) {
        for (int attempt = 1; attempt <= SAVE_ATTEMPTS; attempt++) {
            try {
                store.saveIfAbsent(row);
                return;
            } catch (RuntimeException e) {
                if (attempt == SAVE_ATTEMPTS) {
                    log.error("Could not save the alerted review {} of business {} after {} attempts ({}). "
                            + "It may alert again on the next run.",
                            row.reviewId(), row.businessId(), SAVE_ATTEMPTS, e.getClass().getSimpleName());
                }
            }
        }
    }

    private int saveBaseline(int businessId, List<ReviewData> toBaseline) {
        int saved = 0;
        for (ReviewData review : toBaseline) {
            if (store.saveIfAbsent(baselineRow(businessId, review))) {
                saved++;
            }
        }
        return saved;
    }

    private static AlertMessage toMessage(Business business, ReviewData review, ReviewAnalysis analysis) {
        return new AlertMessage(business.getBusinessName(), review.reviewerName(), review.starRating(),
                review.reviewText(), analysis.suggestedReply());
    }

    private static NewReview alertedRow(int businessId, ReviewData review, ReviewAnalysis analysis) {
        return row(businessId, review, analysis.severityScore(), analysis.suggestedReply(), true);
    }

    /** Baseline reviews are not analysed: no Groq call, so no severity score and no reply. */
    private static NewReview baselineRow(int businessId, ReviewData review) {
        return row(businessId, review, null, null, false);
    }

    private static NewReview row(int businessId, ReviewData review, Integer severity, String reply, boolean alerted) {
        return new NewReview(businessId, review.reviewId(), review.reviewerName(), textOf(review),
                review.starRating(), sentimentOf(review.starRating()), severity, reply, alerted, review.isoDate());
    }

    /** The review_text column is NOT NULL. */
    private static String textOf(ReviewData review) {
        return review.reviewText() == null ? "" : review.reviewText();
    }

    /** Sentiment from the stars. An odd rating is clamped to 1 to 5 first, because fromStars throws for it. */
    private static String sentimentOf(int stars) {
        return Sentiment.fromStars(Math.clamp(stars, 1, 5)).label();
    }

    private CheckResult logged(Business business, CheckResult result) {
        logLine(business.getId(), result.status().name(), result.fetched(), result.alerted(), result.baselineSaved());
        return result;
    }

    /** One line per check: business id, status and counts. Never review text, names or the chat id. */
    private static void logLine(Integer businessId, String status, int fetched, int alerted, int baselineSaved) {
        log.info("Business check: businessId={} status={} fetched={} alerted={} baselineSaved={}",
                businessId, status, fetched, alerted, baselineSaved);
    }

    private static boolean hasChat(Business business) {
        String chatId = business.getTelegramChatId();
        return chatId != null && !chatId.isBlank();
    }

    private record AlertRun(int sent, AlertDeliveryException failure) {
    }
}
