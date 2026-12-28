package com.reviewalert.telegram;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;

/** The same Telegram link API tests on the whole application and a real PostgreSQL (V1 to V5). */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TelegramLinkApiDatabaseTest extends TelegramLinkApiTests {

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
    String chatOf(int businessId) {
        return jdbc.queryForObject("select telegram_chat_id from businesses where id = ?", String.class, businessId);
    }

    @Override
    List<String> openHashes(int businessId) {
        return jdbc.queryForList("select token_hash from telegram_link_tokens where business_id = ? and used_at is null",
                String.class, businessId);
    }
}
