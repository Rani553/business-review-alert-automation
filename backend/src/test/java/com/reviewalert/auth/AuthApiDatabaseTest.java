package com.reviewalert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;

/**
 * The same API tests as {@link AuthApiLocalTest}, on the whole application and a real PostgreSQL
 * (V1, V2 and V3 applied), plus what is actually stored.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Import(AuthApiTests.CommonBeans.class)
class AuthApiDatabaseTest extends AuthApiTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    JdbcTemplate jdbc;

    @Override
    void removeOwner(String email) {
        jdbc.update("delete from owners where email = ?", email);
    }

    @Test
    void thePasswordIsStoredAsABcryptHashAndNeverAsPlainText() throws Exception {
        String email = uniqueEmail();
        signup(email, "STORED-PASSWORD-1");

        String stored = jdbc.queryForObject("select password_hash from owners where email = ?", String.class, email);

        assertThat(stored).startsWith("$2").hasSize(60).doesNotContain("STORED-PASSWORD-1");
    }

    @Test
    void theEmailIsStoredTrimmedAndLowercased() throws Exception {
        String email = uniqueEmail();
        signup("  " + email.toUpperCase() + " ", PASSWORD);

        Integer count = jdbc.queryForObject("select count(*) from owners where email = ?", Integer.class, email);

        assertThat(count).isEqualTo(1);
    }

    @Test
    void signupDoesNotTouchAnyBusiness() throws Exception {
        int ownersBefore = jdbc.queryForObject("select count(*) from owners", Integer.class);
        jdbc.update("insert into businesses (business_name, maps_url) values ('Untouched Cafe', 'place-untouched')");

        signup(uniqueEmail(), PASSWORD);

        assertThat(jdbc.queryForObject("select owner_id from businesses where maps_url = 'place-untouched'",
                Integer.class)).isNull();
        assertThat(jdbc.queryForObject("select count(*) from owners", Integer.class)).isEqualTo(ownersBefore + 1);
        jdbc.update("delete from businesses where maps_url = 'place-untouched'");
    }

    @Test
    void twoSignupsWithTheSameEmailAtTheSameMomentGiveOneCreatedAndOneConflict() throws Exception {
        String email = uniqueEmail();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> attempt = () -> {
                MvcResult result = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, PASSWORD))).andReturn();
                return result.getResponse().getStatus();
            };

            List<Future<Integer>> results = executor.invokeAll(List.of(attempt, attempt), 60, TimeUnit.SECONDS);

            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(201, 409);
            assertThat(jdbc.queryForObject("select count(*) from owners where email = ?", Integer.class, email))
                    .isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }
}
