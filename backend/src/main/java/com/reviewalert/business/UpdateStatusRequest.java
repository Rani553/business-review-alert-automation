package com.reviewalert.business;

/**
 * The body of {@code PATCH /api/businesses/{id}}: only the status. Anything else in the body is
 * ignored. The status is checked by the service, which answers with our own message.
 */
public record UpdateStatusRequest(String status) {
}
