package com.reviewalert.provider;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The files in test resources are copies of reference/ and come wrapped in a one-element array
 * (n8n output). SerpApi itself returns the plain object, so this unwraps it.
 */
final class SampleResponses {

    static final String MASHI = "serpapi-sample-mashi-biryani.json";
    static final String TUNDAY = "serpapi-sample-tunday-kababi.json";

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private SampleResponses() {
    }

    static String load(String fileName) {
        try (InputStream in = SampleResponses.class.getClassLoader().getResourceAsStream(fileName)) {
            if (in == null) {
                throw new IllegalStateException("Missing test resource " + fileName);
            }
            JsonNode root = MAPPER.readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            JsonNode response = root.isArray() ? root.get(0) : root;
            return MAPPER.writeValueAsString(response);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
