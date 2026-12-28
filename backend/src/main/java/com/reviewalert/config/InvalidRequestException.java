package com.reviewalert.config;

/** One request field is not acceptable. The message is ours and never contains the submitted value. */
public class InvalidRequestException extends RuntimeException {

    private final String field;

    public InvalidRequestException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
