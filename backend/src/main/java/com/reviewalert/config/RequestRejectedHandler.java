package com.reviewalert.config;

import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Answers {@link InvalidRequestException} with the same 400 body as a failed body validation. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class RequestRejectedHandler {

    @ExceptionHandler(InvalidRequestException.class)
    ResponseEntity<Map<String, Object>> invalid(InvalidRequestException e) {
        Map<String, Object> body = ApiErrorBodies.of(HttpStatus.BAD_REQUEST, "Invalid request");
        body.put("fields", Map.of(e.getField(), e.getMessage()));
        return ResponseEntity.badRequest().body(body);
    }
}
