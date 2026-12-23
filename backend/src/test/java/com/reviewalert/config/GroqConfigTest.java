package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.reviewalert.ai.ReplySuggester;
import com.reviewalert.ai.ReviewAnalysis;
import com.reviewalert.review.ReviewData;
import com.sun.net.httpserver.HttpServer;

/** Uses a throwaway HTTP server on the loopback address only. Nothing leaves this machine. */
class GroqConfigTest {

    private static final ReviewData REVIEW =
            new ReviewData("r1", "name", "text", 1, Instant.parse("2026-09-08T13:32:25Z"));
    private static final String ANSWER = "{\"choices\":[{\"message\":{\"content\":"
            + "\"{\\\"severity_score\\\": 6, \\\"suggested_reply\\\": \\\"Sorry.\\\"}\"}}]}";

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String startServer(long delayMillis, AtomicReference<String> authorization, AtomicReference<String> body)
            throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/chat/completions", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMillis);
                byte[] answer = ANSWER.getBytes(StandardCharsets.UTF_8);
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
    void withoutAKeyItFallsBackAndSendsNothing() {
        GroqProperties properties = new GroqProperties(
                "http://localhost:1", "openai/gpt-oss-120b", Duration.ofSeconds(20), "");
        ReplySuggester suggester = new GroqConfig().replySuggester(properties);

        ReviewAnalysis analysis = suggester.analyze("Cafe", REVIEW);

        assertThat(analysis).isEqualTo(ReviewAnalysis.fallbackFor(1));
    }

    @Test
    void sendsTheConfiguredModelAndKeyToTheConfiguredBaseUrl() throws IOException {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        String baseUrl = startServer(0, authorization, body);
        GroqProperties properties = new GroqProperties(baseUrl, "my/model", Duration.ofSeconds(5), "key-abc");

        ReviewAnalysis analysis = new GroqConfig().replySuggester(properties).analyze("Cafe", REVIEW);

        assertThat(analysis).isEqualTo(new ReviewAnalysis(6, "Sorry.", false));
        assertThat(authorization.get()).isEqualTo("Bearer key-abc");
        assertThat(body.get()).contains("\"model\":\"my/model\"");
    }

    @Test
    void aSlowAnswerGivesAFallbackBecauseOfTheConfiguredTimeout() throws IOException {
        String baseUrl = startServer(1500, new AtomicReference<>(), new AtomicReference<>());
        GroqProperties properties = new GroqProperties(baseUrl, "my/model", Duration.ofMillis(300), "key-abc");

        ReviewAnalysis analysis = new GroqConfig().replySuggester(properties).analyze("Cafe", REVIEW);

        assertThat(analysis).isEqualTo(ReviewAnalysis.fallbackFor(1));
    }
}
