package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * Guards the rule that the filter is pure: no Spring, no database, no clock, no logging, and no
 * Sentiment (it compares the star rating directly, so an odd rating can never throw).
 * It reads the compiled class and looks for the names in its constant pool.
 */
class ReviewFilterDependenciesTest {

    private static String constantPoolText(Class<?> type) throws IOException {
        String resource = type.getName().replace('.', '/') + ".class";
        try (InputStream in = type.getClassLoader().getResourceAsStream(resource)) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    @Test
    void theFilterDoesNotUseSpringJpaClockLoggingOrSentiment() throws IOException {
        for (Class<?> type : new Class<?>[] {ReviewFilter.class, FilterResult.class}) {
            String text = constantPoolText(type);

            assertThat(text).as(type.getSimpleName())
                    .doesNotContain("org/springframework")
                    .doesNotContain("jakarta/persistence")
                    .doesNotContain("java/sql")
                    .doesNotContain("java/time/Clock")
                    .doesNotContain("org/slf4j")
                    .doesNotContain("java/util/logging")
                    .doesNotContain("com/reviewalert/review/Sentiment")
                    // a method called "now", as in Instant.now(): CONSTANT_Utf8, length 3
                    .doesNotContain("\u0001\u0000\u0003now");
        }
    }
}
