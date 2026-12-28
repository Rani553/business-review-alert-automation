package com.reviewalert.provider;

/** The place search failed. The message is short and never contains the API key or the search text. */
public class PlaceSearchException extends RuntimeException {

    public PlaceSearchException(String message) {
        super(message);
    }
}
