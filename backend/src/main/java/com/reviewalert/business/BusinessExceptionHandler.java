package com.reviewalert.business;

import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.reviewalert.config.ApiErrorBodies;

/** The answers to the business API problems. The messages are fixed and carry no data. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class BusinessExceptionHandler {

    @ExceptionHandler(BusinessNotFoundException.class)
    ResponseEntity<Map<String, Object>> notFound(BusinessNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiErrorBodies.of(HttpStatus.NOT_FOUND, e.getMessage()));
    }

    @ExceptionHandler(DuplicatePlaceException.class)
    ResponseEntity<Map<String, Object>> duplicate(DuplicatePlaceException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiErrorBodies.of(HttpStatus.CONFLICT, e.getMessage()));
    }
}
