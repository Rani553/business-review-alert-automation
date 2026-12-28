package com.reviewalert.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;

/** The small JSON body every API error has: a status and a message of ours. */
public final class ApiErrorBodies {

    private ApiErrorBodies() {
    }

    public static Map<String, Object> of(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("message", message);
        return body;
    }
}
