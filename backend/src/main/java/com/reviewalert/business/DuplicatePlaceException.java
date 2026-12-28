package com.reviewalert.business;

/** The owner already has this place (active or paused). */
public class DuplicatePlaceException extends RuntimeException {

    public DuplicatePlaceException() {
        super("You already added this place");
    }
}
