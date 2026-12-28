package com.reviewalert.telegram;

import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.reviewalert.config.ApiErrorBodies;

/** The answers to the Telegram linking problems. The messages are fixed and carry no data. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class TelegramExceptionHandler {

    @ExceptionHandler(TelegramLinkingUnavailableException.class)
    ResponseEntity<Map<String, Object>> unavailable(TelegramLinkingUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiErrorBodies.of(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage()));
    }
}
