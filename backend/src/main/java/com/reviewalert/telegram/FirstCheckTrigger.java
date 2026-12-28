package com.reviewalert.telegram;

/** Starts the first check of a business that has just been linked. It never waits for the check and never throws. */
public interface FirstCheckTrigger {

    void trigger(int businessId);
}
