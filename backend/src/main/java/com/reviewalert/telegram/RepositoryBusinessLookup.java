package com.reviewalert.telegram;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessRepository;

/** {@link BusinessLookup} on the repository the hourly job uses. Only the first check calls it, never an API request. */
@Component
public class RepositoryBusinessLookup implements BusinessLookup {

    private final BusinessRepository businesses;

    public RepositoryBusinessLookup(BusinessRepository businesses) {
        this.businesses = businesses;
    }

    @Override
    public Optional<Business> find(int businessId) {
        return businesses.findById(businessId);
    }
}
