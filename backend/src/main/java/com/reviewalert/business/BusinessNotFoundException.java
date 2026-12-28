package com.reviewalert.business;

/**
 * There is no such business for this owner. The same exception, and so the same answer, covers a
 * business that does not exist, one that belongs to another owner, one without an owner and one
 * that is deleted, so the answer never tells an owner that someone else's business exists.
 */
public class BusinessNotFoundException extends RuntimeException {

    public BusinessNotFoundException() {
        super("Business not found");
    }
}
