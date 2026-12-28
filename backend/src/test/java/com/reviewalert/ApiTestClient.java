package com.reviewalert;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** A small client for the API tests: signs owners up and sends requests with their token. */
public final class ApiTestClient {

    public static final String PASSWORD = "correct-horse-battery";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final AtomicInteger NEXT_EMAIL = new AtomicInteger();

    private final MockMvc mvc;
    private String lastEmail;

    public ApiTestClient(MockMvc mvc) {
        this.mvc = mvc;
    }

    /** Signs up a new owner and returns the token. */
    public String newOwnerToken() throws Exception {
        String email = "api-owner" + NEXT_EMAIL.incrementAndGet() + "@example.com";
        lastEmail = email;
        MvcResult result = mvc.perform(MockMvcRequestBuilders.post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}")).andReturn();
        return JSON.readTree(result.getResponse().getContentAsString()).path("token").asString();
    }

    /** The email of the owner signed up last. */
    public String lastEmail() {
        return lastEmail;
    }

    public MvcResult get(String path, String token) throws Exception {
        return send(MockMvcRequestBuilders.get(java.net.URI.create(path)), token, null);
    }

    public MvcResult post(String path, String token, String json) throws Exception {
        return send(MockMvcRequestBuilders.post(java.net.URI.create(path)), token, json);
    }

    public MvcResult patch(String path, String token, String json) throws Exception {
        return send(MockMvcRequestBuilders.patch(java.net.URI.create(path)), token, json);
    }

    public MvcResult delete(String path, String token) throws Exception {
        return send(MockMvcRequestBuilders.delete(java.net.URI.create(path)), token, null);
    }

    private MvcResult send(MockHttpServletRequestBuilder request, String token, String json) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(request).andReturn();
    }

    public static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    public static JsonNode json(MvcResult result) throws Exception {
        return JSON.readTree(body(result));
    }
}
