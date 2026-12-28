package com.reviewalert;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.reviewalert.business.BusinessRepository;
import com.reviewalert.business.OwnerBusinessRepository;
import com.reviewalert.review.OwnerReviewRepository;
import com.reviewalert.review.ReviewRepository;

/**
 * Starts the JPA layer without any database connection. Spring Data and Hibernate check every
 * repository query when the repositories are created, so a wrong property name or a query Hibernate
 * cannot parse fails here, on every machine, with no Docker. What the queries return on real data is
 * proven by the PostgreSQL tests in CI.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:postgresql://localhost:1/none",
    "spring.datasource.username=none",
    "spring.datasource.password=none",
    "spring.datasource.hikari.initialization-fail-timeout=-1",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none",
    "spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect"})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RepositoryQueriesBootTest {

    @Autowired
    OwnerBusinessRepository ownerBusinesses;

    @Autowired
    OwnerReviewRepository ownerReviews;

    @Autowired
    BusinessRepository businesses;

    @Autowired
    ReviewRepository reviews;

    @Test
    void everyRepositoryQueryIsValidForHibernate() {
        assertThat(ownerBusinesses).isNotNull();
        assertThat(ownerReviews).isNotNull();
        assertThat(businesses).isNotNull();
        assertThat(reviews).isNotNull();
    }
}
