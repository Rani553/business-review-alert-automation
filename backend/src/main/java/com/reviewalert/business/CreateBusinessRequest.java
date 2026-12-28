package com.reviewalert.business;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The body of {@code POST /api/businesses}. Both fields are trimmed first, so the validation and
 * the database see the same value. Anything else in the body (an owner, a status, a chat id) is
 * ignored. The messages are ours and never contain the submitted value.
 */
public record CreateBusinessRequest(
        @NotBlank(message = "is required") @Size(max = 255, message = "must be at most 255 characters") String placeId,
        @NotBlank(message = "is required") @Size(max = 150, message = "must be at most 150 characters")
        String businessName) {

    public CreateBusinessRequest {
        placeId = placeId == null ? null : placeId.strip();
        businessName = businessName == null ? null : businessName.strip();
    }
}
