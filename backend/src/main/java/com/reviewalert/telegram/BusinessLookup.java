package com.reviewalert.telegram;

import java.util.Optional;

import com.reviewalert.business.Business;

/** Loads a business by id for the first check. A small interface so the check is tested without a database. */
public interface BusinessLookup {

    Optional<Business> find(int businessId);
}
