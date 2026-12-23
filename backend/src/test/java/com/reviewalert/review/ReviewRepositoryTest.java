package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;
import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessRepository;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class ReviewRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    ReviewRepository reviews;

    @Autowired
    BusinessRepository businesses;

    @Autowired
    TestEntityManager entityManager;

    @Test
    void savesAndLoadsAReviewWithDefaults() {
        Business business = businesses.saveAndFlush(new Business("Review Cafe", "place-r", "1"));
        Review saved = reviews.saveAndFlush(new Review(business.getId(), "g-1", "aniket", "bad food", 1));
        entityManager.clear();

        Review loaded = reviews.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getBusinessId()).isEqualTo(business.getId());
        assertThat(loaded.getReviewId()).isEqualTo("g-1");
        assertThat(loaded.getStarRating()).isEqualTo(1);
        assertThat(loaded.getAlerted()).isFalse();
        assertThat(loaded.getCreatedAt()).isNotNull();
    }

    @Test
    void findsTheSavedReviewIdsOfOneBusinessOnly() {
        Business first = businesses.saveAndFlush(new Business("Ids One", "place-i1", "1"));
        Business second = businesses.saveAndFlush(new Business("Ids Two", "place-i2", "2"));
        reviews.saveAndFlush(new Review(first.getId(), "ids-a", "x", "text", 1));
        reviews.saveAndFlush(new Review(first.getId(), "ids-b", "y", "text", 5));
        reviews.saveAndFlush(new Review(second.getId(), "ids-c", "z", "text", 3));

        assertThat(reviews.findReviewIdsByBusinessId(first.getId())).containsExactlyInAnyOrder("ids-a", "ids-b");
        assertThat(reviews.findReviewIdsByBusinessId(second.getId())).containsExactly("ids-c");
    }

    @Test
    void findsAllSavedReviewIdsWithNoLimit() {
        Business business = businesses.saveAndFlush(new Business("Many Reviews", "place-many", "1"));
        List<Review> many = IntStream.range(0, 250)
                .mapToObj(i -> new Review(business.getId(), "many-" + i, "n", "text", 4))
                .toList();
        reviews.saveAllAndFlush(many);

        Set<String> ids = reviews.findReviewIdsByBusinessId(business.getId());

        assertThat(ids).hasSize(250).contains("many-0", "many-249");
    }

    @Test
    void leavesOutRowsWithoutAReviewId() {
        Business business = businesses.saveAndFlush(new Business("No Ids", "place-noid", "1"));
        reviews.saveAndFlush(new Review(business.getId(), null, "a", "text", 2));
        reviews.saveAndFlush(new Review(business.getId(), "has-id", "b", "text", 2));

        assertThat(reviews.findReviewIdsByBusinessId(business.getId())).containsExactly("has-id");
    }

    @Test
    void anUnknownBusinessHasNoSavedReviewIds() {
        assertThat(reviews.findReviewIdsByBusinessId(-1)).isEmpty();
    }

    @Test
    void sameReviewIdTwiceForOneBusinessIsRejected() {
        Business business = businesses.saveAndFlush(new Business("Dup Cafe", "place-d", "1"));
        reviews.saveAndFlush(new Review(business.getId(), "g-dup", "a", "text", 2));

        assertThatThrownBy(() -> reviews.saveAndFlush(new Review(business.getId(), "g-dup", "b", "other", 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
