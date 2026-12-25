package com.reviewalert.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;
import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessRepository;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(RepositoryActiveBusinessSource.class)
class RepositoryActiveBusinessSourceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    RepositoryActiveBusinessSource source;

    @Autowired
    BusinessRepository businesses;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void returnsTheActiveBusinessesAndNotThePausedOnes() {
        Business active = businesses.saveAndFlush(new Business("Active Cafe", "place-a", "1"));
        Business paused = businesses.saveAndFlush(new Business("Paused Cafe", "place-p", "2"));
        jdbc.update("update businesses set status = 'paused' where id = ?", paused.getId());

        assertThat(source.active()).extracting(Business::getId)
                .contains(active.getId()).doesNotContain(paused.getId());
    }
}
