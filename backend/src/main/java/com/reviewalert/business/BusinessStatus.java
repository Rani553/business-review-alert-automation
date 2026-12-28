package com.reviewalert.business;

import java.util.List;

/** The status values of a business, as stored in the status column. */
public final class BusinessStatus {

    public static final String ACTIVE = "active";
    public static final String PAUSED = "paused";
    public static final String DELETED = "deleted";

    /** What an owner can see and reach through the API. A deleted business is gone for the API. */
    public static final List<String> VISIBLE = List.of(ACTIVE, PAUSED);

    private BusinessStatus() {
    }
}
