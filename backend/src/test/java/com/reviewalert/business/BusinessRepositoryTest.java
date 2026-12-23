package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class BusinessRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    BusinessRepository businesses;

    @Autowired
    TestEntityManager entityManager;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DataSource dataSource;

    @Test
    void testsRunOnTheThrowawayContainerNotOnSupabase() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getURL()).isEqualTo(postgres.getJdbcUrl());
        }
    }

    @Test
    void savesAndLoadsABusiness() {
        Business saved = businesses.saveAndFlush(new Business("Test Biryani", "place-123", "555"));
        entityManager.clear();

        Business loaded = businesses.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getBusinessName()).isEqualTo("Test Biryani");
        assertThat(loaded.getPlaceId()).isEqualTo("place-123");
        assertThat(loaded.getStatus()).isEqualTo("active");
    }

    @Test
    void createdAtIsReadAsUtcInstant() {
        Business saved = businesses.saveAndFlush(new Business("Clock Cafe", "place-clock", "555"));
        entityManager.clear();

        Instant createdAt = businesses.findById(saved.getId()).orElseThrow().getCreatedAt();

        assertThat(Duration.between(createdAt, Instant.now()).abs()).isLessThan(Duration.ofMinutes(1));
    }

    @Test
    void findByStatusReturnsOnlyActiveBusinesses() {
        Business active = businesses.saveAndFlush(new Business("Active One", "place-a", "1"));
        Business paused = businesses.saveAndFlush(new Business("Paused One", "place-p", "2"));
        jdbc.update("update businesses set status = 'paused' where id = ?", paused.getId());
        entityManager.clear();

        List<Business> result = businesses.findByStatus("active");

        assertThat(result).extracting(Business::getId).contains(active.getId()).doesNotContain(paused.getId());
    }
}
