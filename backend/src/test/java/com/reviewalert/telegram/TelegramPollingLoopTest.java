package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.reviewalert.auth.MutableClock;
import com.reviewalert.telegram.TelegramApiException.Kind;

@ExtendWith(OutputCaptureExtension.class)
class TelegramPollingLoopTest {

    /** A source that answers from a script. A script entry is a list of updates or an exception. */
    static final class ScriptedSource implements TelegramUpdateSource {
        final Queue<Object> prepares = new ArrayDeque<>();
        final Queue<Object> fetches = new ArrayDeque<>();
        final List<String> events;
        final MutableClock clock;
        Duration pollTime = Duration.ofSeconds(30);
        final List<Long> offsets = new ArrayList<>();

        ScriptedSource(List<String> events, MutableClock clock) {
            this.events = events;
            this.clock = clock;
        }

        @Override
        public void prepare() {
            events.add("prepare");
            Object next = prepares.poll();
            if (next instanceof RuntimeException failure) {
                throw failure;
            }
        }

        @Override
        @SuppressWarnings("unchecked")
        public List<TelegramUpdate> fetch(Long offset) {
            events.add("fetch " + offset);
            offsets.add(offset);
            clock.advance(pollTime);
            Object next = fetches.poll();
            if (next instanceof RuntimeException failure) {
                throw failure;
            }
            return next == null ? List.of() : (List<TelegramUpdate>) next;
        }
    }

    private final MutableClock clock = MutableClock.startingAt("2026-12-29T10:00:00Z");
    private final List<String> events = new ArrayList<>();
    private final List<Duration> sleeps = new ArrayList<>();
    private ScriptedSource source;
    private double jitter;
    private java.util.function.Consumer<TelegramUpdate> handler;
    private TelegramPollingLoop loop;

    @BeforeEach
    void setUp() {
        source = new ScriptedSource(events, clock);
        jitter = 0;
        handler = update -> events.add("handle " + update.updateId());
        rebuild();
    }

    private void rebuild() {
        loop = new TelegramPollingLoop(source, update -> handler.accept(update), clock, () -> jitter,
                duration -> sleeps.add(duration));
    }

    private static TelegramUpdate update(long id) {
        return new TelegramUpdate(id, "5001", "private", "/start x");
    }

    private static TelegramApiException error(Kind kind) {
        return new TelegramApiException(kind, "Telegram returned HTTP 500");
    }

    private static TelegramApiException error(Kind kind, Duration retryAfter) {
        return new TelegramApiException(kind, "Telegram returned HTTP 429", retryAfter);
    }

    // --- offsets: no replay of old messages ---

    @Test
    void theWebhookIsRemovedOnceBeforeTheFirstPoll() {
        loop.step();
        loop.step();

        assertThat(events).containsExactly("prepare", "fetch null", "fetch null");
    }

    @Test
    void theOffsetIsTheLastHandledUpdatePlusOneAndIsSentOnlyAfterTheWholeBatch() {
        source.fetches.add(List.of(update(5), update(6), update(7)));

        loop.step();
        loop.step();

        assertThat(events).containsExactly("prepare", "fetch null", "handle 5", "handle 6", "handle 7", "fetch 8");
    }

    @Test
    void anEmptyAnswerKeepsTheOffset() {
        source.fetches.add(List.of(update(10)));

        loop.step();
        loop.step();
        loop.step();

        assertThat(source.offsets).containsExactly(null, 11L, 11L);
    }

    @Test
    void aFailedUpdateIsSkippedTheOthersAreHandledAndTheOffsetMovesOn(CapturedOutput output) {
        handler = update -> {
            events.add("handle " + update.updateId());
            if (update.updateId() == 6) {
                throw new IllegalStateException("row value SECRET-ROW");
            }
        };
        rebuild();
        source.fetches.add(List.of(update(5), update(6), update(7)));

        loop.step();
        loop.step();

        assertThat(events).containsExactly("prepare", "fetch null", "handle 5", "handle 6", "handle 7", "fetch 8");
        assertThat(output.getAll()).contains("IllegalStateException").doesNotContain("SECRET-ROW");
    }

    @Test
    void aGoodBatchNeedsNoWait() {
        source.fetches.add(List.of(update(1)));

        assertThat(loop.step()).isEqualTo(Duration.ZERO);
    }

    // --- no hot loop ---

    @Test
    void anEmptyAnswerThatCameBackAtOnceGetsAShortWaitSoNothingSpins() {
        source.pollTime = Duration.ZERO;

        assertThat(loop.step()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void anEmptyAnswerAfterARealLongPollNeedsNoWait() {
        source.pollTime = Duration.ofSeconds(30);

        assertThat(loop.step()).isEqualTo(Duration.ZERO);
    }

    @Test
    void errorsWaitOneTwoFourSecondsAndSoOnUpToAMinute() {
        for (int i = 0; i < 9; i++) {
            source.fetches.add(error(Kind.FAILED));
        }

        List<Duration> waits = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            waits.add(loop.step());
        }

        assertThat(waits).extracting(Duration::toSeconds).containsExactly(1L, 2L, 4L, 8L, 16L, 32L, 60L, 60L, 60L);
    }

    @Test
    void theWaitGrowsByUpToAQuarterWithJitter() {
        jitter = 1.0;
        source.fetches.add(error(Kind.FAILED));

        assertThat(loop.step()).isEqualTo(Duration.ofMillis(1250));
    }

    @Test
    void aGoodAnswerStartsTheBackoffOver() {
        source.fetches.add(error(Kind.FAILED));
        source.fetches.add(error(Kind.FAILED));
        source.fetches.add(List.of());
        source.fetches.add(error(Kind.FAILED));

        loop.step();
        loop.step();
        loop.step();

        assertThat(loop.step()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void aConflictWaitsHalfAMinute() {
        source.fetches.add(error(Kind.CONFLICT));
        source.fetches.add(error(Kind.CONFLICT));

        assertThat(loop.step()).isEqualTo(Duration.ofSeconds(30));
        assertThat(loop.step()).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void aWrongOrMissingTokenWaitsFiveMinutes() {
        source.fetches.add(error(Kind.UNAUTHORIZED));
        source.fetches.add(error(Kind.NOT_CONFIGURED));

        assertThat(loop.step()).isEqualTo(Duration.ofMinutes(5));
        assertThat(loop.step()).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void telegramsRetryAfterIsUsedButCappedAtFiveMinutesAndNeverBelowASecond() {
        source.fetches.add(error(Kind.RATE_LIMITED, Duration.ofSeconds(7)));
        source.fetches.add(error(Kind.RATE_LIMITED, Duration.ofHours(3)));
        source.fetches.add(error(Kind.RATE_LIMITED, Duration.ZERO));

        assertThat(loop.step()).isEqualTo(Duration.ofSeconds(7));
        assertThat(loop.step()).isEqualTo(Duration.ofMinutes(5));
        assertThat(loop.step()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void ifTheWebhookCannotBeRemovedThePollIsNotTriedAndPrepareIsRepeated() {
        source.prepares.add(error(Kind.FAILED));

        assertThat(loop.step()).isEqualTo(Duration.ofSeconds(1));
        assertThat(events).containsExactly("prepare");

        assertThat(loop.step()).isEqualTo(Duration.ZERO);
        assertThat(events).containsExactly("prepare", "prepare", "fetch null");
    }

    // --- what is logged ---

    @Test
    void aConflictIsLoggedWithFixedWordsAndAtMostOncePerMinute(CapturedOutput output) {
        source.pollTime = Duration.ZERO;
        for (int i = 0; i < 50; i++) {
            source.fetches.add(error(Kind.CONFLICT));
        }

        for (int i = 0; i < 50; i++) {
            loop.step();
            clock.advance(Duration.ofSeconds(1));
        }

        long lines = output.getAll().lines().filter(line -> line.contains("another poller or a webhook is active")).count();
        assertThat(lines).isBetween(1L, 2L);
    }

    @Test
    void theTokenAndUpdateContentNeverReachTheLog(CapturedOutput output) {
        source.fetches.add(List.of(new TelegramUpdate(1, "999888777", "private", "/start SECRET-LINK-TOKEN")));
        source.fetches.add(error(Kind.UNAUTHORIZED));
        source.fetches.add(error(Kind.FAILED));
        source.fetches.add(error(Kind.RATE_LIMITED, Duration.ofSeconds(3)));

        for (int i = 0; i < 4; i++) {
            loop.step();
        }

        assertThat(output.getAll()).doesNotContain("999888777").doesNotContain("SECRET-LINK-TOKEN");
    }

    // --- run() ---

    @Test
    void runStopsWhenTheThreadIsInterruptedDuringAWait() {
        source.fetches.add(error(Kind.FAILED));
        source.fetches.add(error(Kind.FAILED));
        int[] sleepsSeen = {0};
        loop = new TelegramPollingLoop(source, update -> { }, clock, () -> 0, duration -> {
            sleepsSeen[0]++;
            if (sleepsSeen[0] == 2) {
                throw new InterruptedException();
            }
            sleeps.add(duration);
        });

        loop.run();

        assertThat(sleeps).containsExactly(Duration.ofSeconds(1));
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
        Thread.interrupted();
    }

    @Test
    void runDoesNotStartWhenTheThreadIsAlreadyInterrupted() {
        Thread.currentThread().interrupt();

        loop.run();

        assertThat(events).isEmpty();
        Thread.interrupted();
    }
}
