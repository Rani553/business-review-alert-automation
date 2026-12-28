package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;

/**
 * The same API tests as {@link BusinessApiLocalTest}, on the whole application and a real
 * PostgreSQL (V1 to V4 applied). This is where the owner scoping of the real queries is proven.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class BusinessApiDatabaseTest extends BusinessApiTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    JdbcTemplate jdbc;

    @Override
    int seedBusiness(Integer ownerId, String name, String placeId, String chatId, String status) {
        return jdbc.queryForObject("insert into businesses (business_name, maps_url, telegram_chat_id, status, "
                + "owner_id) values (?, ?, ?, ?, ?) returning id", Integer.class, name, placeId, chatId, status,
                ownerId);
    }

    @Override
    String storedStatus(int id) {
        return jdbc.queryForObject("select status from businesses where id = ?", String.class, id);
    }

    @Override
    void setStoredStatus(int id, String status) {
        jdbc.update("update businesses set status = ? where id = ?", status, id);
    }

    @Test
    void theBusinessIsStoredForTheCallerWithNoChatAndStatusActive() throws Exception {
        String token = api.newOwnerToken();
        int ownerId = ownerIdOf(token);

        int id = createBusiness(token, newPlaceId(), "Stored Cafe");

        assertThat(jdbc.queryForObject("select owner_id from businesses where id = ?", Integer.class, id))
                .isEqualTo(ownerId);
        assertThat(jdbc.queryForObject("select telegram_chat_id from businesses where id = ?", String.class, id))
                .isNull();
        assertThat(storedStatus(id)).isEqualTo("active");
    }

    @Test
    void twoCreatesOfTheSamePlaceAtTheSameMomentGiveOneCreatedAndOneConflict() throws Exception {
        String token = api.newOwnerToken();
        String placeId = newPlaceId();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> attempt = () -> {
                MvcResult result = api.post("/api/businesses", token, createBody(placeId, "Race Cafe"));
                return result.getResponse().getStatus();
            };

            List<Future<Integer>> results = executor.invokeAll(List.of(attempt, attempt), 60, TimeUnit.SECONDS);

            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(201, 409);
            assertThat(jdbc.queryForObject("select count(*) from businesses where maps_url = ?", Integer.class,
                    placeId)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }
}
