package com.reviewalert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What the V4 migration changes: one unique index on (owner_id, maps_url) for businesses that are not deleted. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class SchemaV4Test {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    JdbcTemplate jdbc;

    private int newOwner(String email) {
        return jdbc.queryForObject("insert into owners (email, password_hash) values (?, 'x') returning id",
                Integer.class, email);
    }

    private void addBusiness(Integer ownerId, String placeId, String status) {
        jdbc.update("insert into businesses (business_name, maps_url, status, owner_id) values ('B', ?, ?, ?)",
                placeId, status, ownerId);
    }

    @Test
    void theSamePlaceTwiceForOneOwnerIsRejected() {
        int owner = newOwner("v4-a@example.com");
        addBusiness(owner, "v4-place-1", "active");

        assertThatThrownBy(() -> addBusiness(owner, "v4-place-1", "paused"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void anotherOwnerMayHaveTheSamePlace() {
        addBusiness(newOwner("v4-b1@example.com"), "v4-place-2", "active");

        addBusiness(newOwner("v4-b2@example.com"), "v4-place-2", "active");

        assertThat(jdbc.queryForObject("select count(*) from businesses where maps_url = 'v4-place-2'",
                Integer.class)).isEqualTo(2);
    }

    @Test
    void aDeletedBusinessDoesNotBlockTheSamePlace() {
        int owner = newOwner("v4-c@example.com");
        addBusiness(owner, "v4-place-3", "deleted");

        addBusiness(owner, "v4-place-3", "active");
        addBusiness(owner, "v4-place-3", "deleted");

        assertThat(jdbc.queryForObject("select count(*) from businesses where maps_url = 'v4-place-3'",
                Integer.class)).isEqualTo(3);
    }

    @Test
    void businessesWithoutAnOwnerAreNotAffected() {
        addBusiness(null, "v4-place-4", "active");

        addBusiness(null, "v4-place-4", "active");

        assertThat(jdbc.queryForObject("select count(*) from businesses where maps_url = 'v4-place-4'",
                Integer.class)).isEqualTo(2);
    }

    @Test
    void theIndexIsPartialAndUnique() {
        String definition = jdbc.queryForObject(
                "select indexdef from pg_indexes where indexname = 'businesses_owner_place_unique'", String.class);

        assertThat(definition).contains("UNIQUE").contains("(owner_id, maps_url)").contains("owner_id IS NOT NULL");
    }
}
