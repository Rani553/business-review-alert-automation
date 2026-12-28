package com.reviewalert.place;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.reviewalert.config.ApiErrorBodies;
import com.reviewalert.provider.PlaceSearchException;

/**
 * The answers to the place search problems. A provider failure is logged by class name only and
 * answered with a fixed message: SerpApi's own text never reaches the client.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class PlaceExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(PlaceExceptionHandler.class);

    @ExceptionHandler(PlaceSearchLimitException.class)
    ResponseEntity<Map<String, Object>> limitReached(PlaceSearchLimitException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.getRetryAfter().toSeconds()))
                .body(ApiErrorBodies.of(HttpStatus.TOO_MANY_REQUESTS, e.getMessage()));
    }

    @ExceptionHandler(PlaceSearchException.class)
    ResponseEntity<Map<String, Object>> providerFailed(PlaceSearchException e) {
        log.warn("Place search failed: {}", e.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(ApiErrorBodies.of(HttpStatus.BAD_GATEWAY, "Place search is unavailable"));
    }
}
