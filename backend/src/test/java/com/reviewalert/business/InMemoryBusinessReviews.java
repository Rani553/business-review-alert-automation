package com.reviewalert.business;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.reviewalert.review.BusinessReviews;
import com.reviewalert.review.ReviewItem;
import com.reviewalert.review.ReviewPage;

/**
 * A fake {@link BusinessReviews} for the HTTP tests. It has the same order and the same owner rule
 * as the database query: the reviews of a business are only given to the owner of that business.
 */
public final class InMemoryBusinessReviews implements BusinessReviews {

    private record Row(int businessId, int order, SeededReview review) {
    }

    private final InMemoryOwnerBusinesses businesses;
    private final List<Row> rows = new ArrayList<>();

    public InMemoryBusinessReviews(InMemoryOwnerBusinesses businesses) {
        this.businesses = businesses;
    }

    synchronized void seed(int businessId, SeededReview review) {
        rows.add(new Row(businessId, rows.size(), review));
    }

    @Override
    public synchronized ReviewPage page(int ownerId, int businessId, int page, int size) {
        if (businesses.find(ownerId, businessId).isEmpty()) {
            return new ReviewPage(List.of(), page, size, 0, 0);
        }
        Comparator<Row> newestFirst = Comparator
                .comparing((Row r) -> r.review().reviewedAt(),
                        Comparator.nullsFirst(Comparator.<Instant>naturalOrder()))
                .thenComparing(r -> r.review().createdAt()).thenComparing(Row::order).reversed();
        List<Row> mine = rows.stream().filter(r -> r.businessId() == businessId).sorted(newestFirst).toList();
        int from = (int) Math.min((long) page * size, mine.size());
        int to = Math.min(from + size, mine.size());
        List<ReviewItem> items = mine.subList(from, to).stream().map(InMemoryBusinessReviews::toItem).toList();
        return new ReviewPage(items, page, size, mine.size(), (mine.size() + size - 1) / size);
    }

    private static ReviewItem toItem(Row row) {
        SeededReview r = row.review();
        return new ReviewItem(r.reviewerName(), r.rating(), r.text(), r.sentiment(), r.severity(),
                r.suggestedReply(), r.alerted(), r.reviewedAt());
    }
}
