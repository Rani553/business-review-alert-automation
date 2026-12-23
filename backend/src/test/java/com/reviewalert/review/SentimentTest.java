package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SentimentTest {

    @ParameterizedTest
    @CsvSource({
        "1, NEGATIVE",
        "2, NEGATIVE",
        "3, NEUTRAL",
        "4, POSITIVE",
        "5, POSITIVE"
    })
    void mapsOneToFiveStars(int stars, Sentiment expected) {
        assertThat(Sentiment.fromStars(stars)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 6, 100})
    void ratingOutsideOneToFiveIsRejected(int stars) {
        assertThatThrownBy(() -> Sentiment.fromStars(stars))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(String.valueOf(stars));
    }

    @Test
    void labelIsTheDatabaseSpelling() {
        assertThat(Sentiment.POSITIVE.label()).isEqualTo("Positive");
        assertThat(Sentiment.NEUTRAL.label()).isEqualTo("Neutral");
        assertThat(Sentiment.NEGATIVE.label()).isEqualTo("Negative");
    }
}
