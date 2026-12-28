package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class CheckGateTest {

    private final CheckGate gate = new CheckGate();

    @Test
    void aBusinessCanBeEnteredOnceUntilItIsLeft() {
        assertThat(gate.tryEnter(1)).isTrue();
        assertThat(gate.tryEnter(1)).isFalse();

        gate.leave(1);

        assertThat(gate.tryEnter(1)).isTrue();
    }

    @Test
    void businessesAreIndependent() {
        assertThat(gate.tryEnter(1)).isTrue();
        assertThat(gate.tryEnter(2)).isTrue();
    }

    @Test
    void leavingABusinessThatWasNotEnteredIsHarmless() {
        gate.leave(7);

        assertThat(gate.tryEnter(7)).isTrue();
    }

    @Test
    void ofManyThreadsAtTheSameMomentExactlyOneEnters() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Boolean>> attempts = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                attempts.add(() -> gate.tryEnter(5));
            }

            long winners = 0;
            for (Future<Boolean> result : executor.invokeAll(attempts, 30, TimeUnit.SECONDS)) {
                winners += result.get() ? 1 : 0;
            }

            assertThat(winners).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }
}
