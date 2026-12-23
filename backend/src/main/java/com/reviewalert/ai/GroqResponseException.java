package com.reviewalert.ai;

/**
 * The Groq answer could not be used. The message is always a short fixed reason such as
 * "invalid JSON", never any text from the answer, so it is safe to log.
 */
class GroqResponseException extends RuntimeException {

    GroqResponseException(String reason) {
        super(reason);
    }
}
