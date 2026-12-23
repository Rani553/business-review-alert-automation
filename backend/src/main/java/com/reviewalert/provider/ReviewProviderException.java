package com.reviewalert.provider;

/** The reviews could not be fetched. The message is short and never contains the API key. */
public class ReviewProviderException extends RuntimeException {

    public ReviewProviderException(String message) {
        super(message);
    }
}
