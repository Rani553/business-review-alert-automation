package com.reviewalert.auth;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JpaOwnerAccounts.class)
// No test transaction: a failed statement would abort it in PostgreSQL, and in production each call is its own transaction.
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaOwnerAccountsTest extends OwnerAccountsContract {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    JpaOwnerAccounts accounts;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void deleteTheOwners() {
        jdbc.update("delete from owners");
    }

    @Override
    OwnerAccounts accounts() {
        return accounts;
    }
}
