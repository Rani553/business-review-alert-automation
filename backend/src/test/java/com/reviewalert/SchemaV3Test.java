package com.reviewalert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessRepository;

/** What the V3 migration changes. V1, V2 and V3 all run on an empty throwaway database. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class SchemaV3Test {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    BusinessRepository businesses;

    @Autowired
    TestEntityManager entityManager;

    @Autowired
    JdbcTemplate jdbc;

    private int insertOwner(String email) {
        return jdbc.queryForObject(
                "insert into owners (email, password_hash) values (?, 'hash') returning id", Integer.class, email);
    }

    @Test
    void anExistingStyleBusinessHasNoOwner() {
        Business saved = businesses.saveAndFlush(new Business("Old Cafe", "place-old", "1"));
        entityManager.clear();

        assertThat(businesses.findById(saved.getId()).orElseThrow().getOwnerId()).isNull();
    }

    @Test
    void aBusinessCanBelongToAnOwner() {
        Business saved = businesses.saveAndFlush(new Business("Owned Cafe", "place-owned", "1"));
        int ownerId = insertOwner("owner@example.com");
        jdbc.update("update businesses set owner_id = ? where id = ?", ownerId, saved.getId());
        entityManager.clear();

        assertThat(businesses.findById(saved.getId()).orElseThrow().getOwnerId()).isEqualTo(ownerId);
    }

    @Test
    void aBusinessCannotPointToAnOwnerThatDoesNotExist() {
        Business saved = businesses.saveAndFlush(new Business("Orphan Cafe", "place-orphan", "1"));

        assertThatThrownBy(() -> jdbc.update("update businesses set owner_id = 999999 where id = ?", saved.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theEmailMustBeUnique() {
        insertOwner("same@example.com");

        assertThatThrownBy(() -> insertOwner("same@example.com")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theEmailMustBeLowercaseInTheDatabaseToo() {
        assertThatThrownBy(() -> insertOwner("Upper@Example.com")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void createdAtIsATimestampWithTimeZoneFilledByTheDatabase() {
        String type = jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_name = 'owners' and column_name = 'created_at'""", String.class);
        int id = insertOwner("dated@example.com");

        assertThat(type).isEqualTo("timestamp with time zone");
        assertThat(jdbc.queryForObject("select created_at from owners where id = ?", Object.class, id)).isNotNull();
    }

    @Test
    void theOwnerIdColumnOfBusinessesIsOptionalAndIndexed() {
        String nullable = jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_name = 'businesses' and column_name = 'owner_id'""", String.class);
        List<String> indexes = jdbc.queryForList(
                "select indexname from pg_indexes where tablename = 'businesses'", String.class);

        assertThat(nullable).isEqualTo("YES");
        assertThat(indexes).contains("businesses_owner_id_idx");
    }

    @Test
    void rowLevelSecurityIsOnForOwnersLikeForTheOtherTables() {
        Boolean rls = jdbc.queryForObject(
                "select relrowsecurity from pg_class where relname = 'owners'", Boolean.class);

        assertThat(rls).isTrue();
    }
}
