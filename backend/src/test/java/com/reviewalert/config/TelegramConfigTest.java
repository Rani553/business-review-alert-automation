package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.reviewalert.alert.AlertDeliveryException;
import com.reviewalert.alert.AlertMessage;
import com.reviewalert.alert.AlertSender;
import com.sun.net.httpserver.HttpServer;

/** Uses a throwaway HTTP server on the loopback address only. Nothing leaves this machine. */
class TelegramConfigTest {

    private static final AlertMessage MESSAGE = new AlertMessage("Cafe", "Asha", 1, "Bad", null);

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String startServer(long delayMillis, AtomicReference<String> path, AtomicReference<String> body)
            throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().getRawPath());
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMillis);
                byte[] answer = "{\"ok\":true,\"result\":{}}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, answer.length);
                exchange.getResponseBody().write(answer);
            } catch (InterruptedException | IOException e) {
                // the client gave up (timeout); nothing to answer
            } finally {
                exchange.close();
            }
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Test
    void withoutATokenItThrowsAndSendsNothing() {
        TelegramProperties properties = new TelegramProperties("http://localhost:1", Duration.ofSeconds(15), "");
        AlertSender sender = new TelegramConfig().alertSender(properties);

        Throwable thrown = catchThrowable(() -> sender.send("123", MESSAGE));

        assertThat(thrown).isInstanceOf(AlertDeliveryException.class).hasMessage("TELEGRAM_BOT_TOKEN is not set");
    }

    @Test
    void sendsToTheConfiguredBaseUrlWithTheTokenInThePath() throws IOException {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        String baseUrl = startServer(0, path, body);
        TelegramProperties properties = new TelegramProperties(baseUrl, Duration.ofSeconds(5), "123456:abc-DEF_1");

        new TelegramConfig().alertSender(properties).send("555", MESSAGE);

        assertThat(path.get()).isEqualTo("/bot123456:abc-DEF_1/sendMessage");
        assertThat(body.get()).contains("\"chat_id\":\"555\"");
    }

    @Test
    void aSlowAnswerThrowsBecauseOfTheConfiguredTimeout() throws IOException {
        String baseUrl = startServer(1500, new AtomicReference<>(), new AtomicReference<>());
        TelegramProperties properties = new TelegramProperties(baseUrl, Duration.ofMillis(300), "123456:abc");

        Throwable thrown = catchThrowable(() -> new TelegramConfig().alertSender(properties).send("555", MESSAGE));

        assertThat(thrown).isInstanceOf(AlertDeliveryException.class).hasMessage("Telegram request timed out");
    }
}
