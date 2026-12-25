package com.reviewalert.review;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * {@link ReviewStore} on PostgreSQL. Each call is one statement in its own short transaction, so
 * no database connection is held while the business check waits for Groq or Telegram.
 */
@Repository
public class JdbcReviewStore implements ReviewStore {

    /** The conflict target is explicit: any other constraint failure must raise an error, not vanish. */
    private static final String INSERT_IF_ABSENT = """
            insert into reviews (business_id, review_id, reviewer_name, review_text, star_rating,
                                 sentiment, severity_score, suggested_reply, alerted, reviewed_at)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            on conflict (business_id, review_id) do nothing
            """;

    private static final int[] INSERT_TYPES = {
        Types.INTEGER, Types.VARCHAR, Types.VARCHAR, Types.VARCHAR, Types.INTEGER,
        Types.VARCHAR, Types.INTEGER, Types.VARCHAR, Types.BOOLEAN, Types.TIMESTAMP_WITH_TIMEZONE};

    private final JdbcTemplate jdbc;

    public JdbcReviewStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<String> savedReviewIds(int businessId) {
        return new HashSet<>(jdbc.queryForList(
                "select review_id from reviews where business_id = ? and review_id is not null",
                String.class, businessId));
    }

    @Override
    public boolean saveIfAbsent(NewReview review) {
        Object[] values = {
            review.businessId(), review.reviewId(), review.reviewerName(), review.reviewText(),
            review.starRating(), review.sentiment(), review.severityScore(), review.suggestedReply(),
            review.alerted(), review.reviewedAt() == null ? null : OffsetDateTime.ofInstant(review.reviewedAt(), ZoneOffset.UTC)};
        return jdbc.update(INSERT_IF_ABSENT, values, INSERT_TYPES) > 0;
    }
}
