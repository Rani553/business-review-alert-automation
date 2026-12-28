package com.reviewalert.telegram;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * {@link TelegramLinks} on PostgreSQL. Each method is one transaction. The checks that matter
 * (owner, status, unused, not expired) are part of the SQL statements, so they hold when two
 * requests arrive at the same moment.
 */
@Component
public class JdbcTelegramLinks implements TelegramLinks {

    private static final String VISIBLE = "('active', 'paused')";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public JdbcTelegramLinks(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public boolean createLink(int ownerId, int businessId, String tokenHash, Instant now, Instant expiresAt) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            jdbc.update("delete from telegram_link_tokens t using businesses b "
                    + "where t.business_id = b.id and b.id = ? and b.owner_id = ? and b.status in " + VISIBLE
                    + " and t.used_at is null", businessId, ownerId);
            int inserted = jdbc.update("insert into telegram_link_tokens (business_id, token_hash, created_at, "
                    + "expires_at) select id, cast(? as text), cast(? as timestamptz), cast(? as timestamptz) "
                    + "from businesses where id = ? and owner_id = ? and status in "
                    + VISIBLE, tokenHash, time(now), time(expiresAt), businessId, ownerId);
            return inserted == 1;
        }));
    }

    @Override
    public Optional<LinkedBusiness> consume(String tokenHash, String chatId, Instant now) {
        return transaction.execute(status -> {
            List<Integer> used = jdbc.query("update telegram_link_tokens set used_at = ? where token_hash = ? "
                    + "and used_at is null and expires_at > ? returning business_id",
                    (rs, row) -> rs.getInt(1), time(now), tokenHash, time(now));
            if (used.isEmpty()) {
                return Optional.<LinkedBusiness>empty();
            }
            int businessId = used.get(0);
            List<LinkedBusiness> linked = jdbc.query("update businesses set telegram_chat_id = ? where id = ? "
                    + "and status in " + VISIBLE + " returning business_name, status",
                    (rs, row) -> new LinkedBusiness(businessId, rs.getString(1), rs.getString(2)), chatId, businessId);
            if (linked.isEmpty()) {
                // The business was deleted meanwhile: undo the use of the token.
                status.setRollbackOnly();
                return Optional.<LinkedBusiness>empty();
            }
            return Optional.of(linked.get(0));
        });
    }

    @Override
    public boolean unlink(int ownerId, int businessId) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            int cleared = jdbc.update("update businesses set telegram_chat_id = null where id = ? and owner_id = ? "
                    + "and status in " + VISIBLE, businessId, ownerId);
            if (cleared == 0) {
                return false;
            }
            jdbc.update("delete from telegram_link_tokens where business_id = ? and used_at is null", businessId);
            return true;
        }));
    }

    private static OffsetDateTime time(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
