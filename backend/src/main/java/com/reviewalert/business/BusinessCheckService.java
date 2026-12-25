package com.reviewalert.business;

import java.util.List;

import org.springframework.stereotype.Service;

import com.reviewalert.ai.ReplySuggester;
import com.reviewalert.alert.AlertSender;
import com.reviewalert.provider.ReviewProvider;
import com.reviewalert.review.ReviewData;
import com.reviewalert.review.ReviewStore;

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

    private final ReviewProvider provider;
    private final ReviewStore store;
    private final ReplySuggester suggester;
    private final AlertSender sender;

    public BusinessCheckService(ReviewProvider provider, ReviewStore store, ReplySuggester suggester,
            AlertSender sender) {
        this.provider = provider;
        this.store = store;
        this.suggester = suggester;
        this.sender = sender;
    }

    /**
     * @throws com.reviewalert.provider.ReviewProviderException when the reviews could not be fetched
     */
    public CheckResult check(Business business) {
        if (!hasChat(business)) {
            return CheckResult.skippedNoChat();
        }
        List<ReviewData> fetched = provider.fetchNewestReviews(business.getPlaceId());
        if (fetched.isEmpty()) {
            return CheckResult.noReviews();
        }
        throw new UnsupportedOperationException("Filtering, alerts and saving follow in the next commits");
    }

    private static boolean hasChat(Business business) {
        String chatId = business.getTelegramChatId();
        return chatId != null && !chatId.isBlank();
    }
}
