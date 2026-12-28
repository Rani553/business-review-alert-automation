package com.reviewalert.telegram;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.reviewalert.telegram.TelegramApiException.Kind;

/**
 * The long-polling loop of the bot. {@link #step()} is one round (fetch, handle, move the offset)
 * and says how long to wait before the next one, so the loop never retries in a hurry and is easy
 * to test without threads. {@link #run()} repeats it until the thread is interrupted.
 *
 * <p>Offsets: the next offset (the last handled update id plus one) is kept in memory and sent with
 * the next fetch, after the whole batch has been handled. That fetch is what tells Telegram that the
 * batch is done, so a restart does not bring old messages back. Only an app killed between handling
 * and the next fetch can see the last batch again, and handling it again is harmless.
 *
 * <p>The log has fixed texts only: never the bot token, the URL, a chat id or a message.
 */
public final class TelegramPollingLoop {

    /** Waits between two rounds. {@code Thread.sleep} in production, a fake in the tests. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private static final Logger log = LoggerFactory.getLogger(TelegramPollingLoop.class);
    private static final Duration LOG_EVERY = Duration.ofMinutes(1);
    private static final Duration QUICK_EMPTY_ANSWER = Duration.ofMillis(500);
    private static final Duration SHORT_WAIT = Duration.ofSeconds(1);
    private static final Duration CONFLICT_WAIT = Duration.ofSeconds(30);
    private static final Duration TOKEN_WAIT = Duration.ofMinutes(5);
    private static final Duration MAX_RATE_LIMIT_WAIT = Duration.ofMinutes(5);
    private static final long MAX_BACKOFF_SECONDS = 60;
    private static final double MAX_JITTER = 0.25;

    private final TelegramUpdateSource source;
    private final Consumer<TelegramUpdate> handler;
    private final Clock clock;
    private final DoubleSupplier jitter;
    private final Sleeper sleeper;
    private final Map<Kind, Instant> lastLogged = new EnumMap<>(Kind.class);
    private Long offset;
    private boolean prepared;
    private int failures;

    public TelegramPollingLoop(TelegramUpdateSource source, Consumer<TelegramUpdate> handler, Clock clock,
            DoubleSupplier jitter, Sleeper sleeper) {
        this.source = source;
        this.handler = handler;
        this.clock = clock;
        this.jitter = jitter;
        this.sleeper = sleeper;
    }

    /** Repeats {@link #step()} with the waits it asks for, until the thread is interrupted. */
    public void run() {
        while (!Thread.currentThread().isInterrupted()) {
            Duration wait = step();
            if (!wait.isZero()) {
                try {
                    sleeper.sleep(wait);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    /** One round. @return how long to wait before the next one (zero after a normal long poll) */
    Duration step() {
        if (!prepared) {
            try {
                source.prepare();
                prepared = true;
                log.info("Telegram polling started (a webhook of the bot, if there was one, is removed)");
            } catch (TelegramApiException e) {
                return problem(e);
            }
        }
        Instant started = clock.instant();
        List<TelegramUpdate> updates;
        try {
            updates = source.fetch(offset);
        } catch (TelegramApiException e) {
            return problem(e);
        }
        failures = 0;
        if (updates.isEmpty()) {
            // A real long poll takes seconds. An empty answer at once would make a hot loop.
            boolean tooQuick = Duration.between(started, clock.instant()).compareTo(QUICK_EMPTY_ANSWER) < 0;
            return tooQuick ? SHORT_WAIT : Duration.ZERO;
        }
        handleBatch(updates);
        return Duration.ZERO;
    }

    private void handleBatch(List<TelegramUpdate> updates) {
        long last = -1;
        for (TelegramUpdate update : updates) {
            try {
                handler.accept(update);
            } catch (RuntimeException e) {
                // One bad update must never be fetched again and again: it is skipped.
                log.warn("Telegram update skipped: {}", e.getClass().getSimpleName());
            }
            last = Math.max(last, update.updateId());
        }
        offset = last + 1;
    }

    private Duration problem(TelegramApiException e) {
        failures++;
        Duration wait;
        String text;
        switch (e.kind()) {
            case CONFLICT -> {
                wait = CONFLICT_WAIT;
                text = "Telegram conflict: another poller or a webhook is active";
            }
            case UNAUTHORIZED -> {
                wait = TOKEN_WAIT;
                text = "Telegram refused the bot token";
            }
            case NOT_CONFIGURED -> {
                wait = TOKEN_WAIT;
                text = "TELEGRAM_BOT_TOKEN is not set";
            }
            case RATE_LIMITED -> {
                wait = clamp(e.retryAfter(), SHORT_WAIT, MAX_RATE_LIMIT_WAIT);
                text = "Telegram asked to slow down";
            }
            default -> {
                wait = backoff();
                text = e.getMessage();
            }
        }
        logLimited(e.kind(), text, wait);
        return wait;
    }

    /** 1, 2, 4 seconds and so on up to a minute, plus up to a quarter more so instances do not move in step. */
    private Duration backoff() {
        long seconds = Math.min(MAX_BACKOFF_SECONDS, 1L << Math.min(failures - 1, 6));
        long millis = Math.round(seconds * 1000 * (1 + MAX_JITTER * jitter.getAsDouble()));
        return Duration.ofMillis(millis);
    }

    private static Duration clamp(Duration value, Duration min, Duration max) {
        return value.compareTo(min) < 0 ? min : value.compareTo(max) > 0 ? max : value;
    }

    /** A problem that lasts is logged once a minute per kind, not on every try. */
    private void logLimited(Kind kind, String text, Duration wait) {
        Instant now = clock.instant();
        Instant last = lastLogged.get(kind);
        if (last == null || !now.isBefore(last.plus(LOG_EVERY))) {
            lastLogged.put(kind, now);
            log.warn("Telegram polling problem: {} (next try in {} s)", text, wait.toSeconds());
        }
    }
}
