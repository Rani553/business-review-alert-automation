package com.reviewalert.business;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;

/**
 * The owner API's rules. A business is only ever reached through {@link #require}, which asks for
 * the owner id and the business id together.
 */
@Service
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class BusinessService {

    private final OwnerBusinesses businesses;

    public BusinessService(OwnerBusinesses businesses) {
        this.businesses = businesses;
    }

    public BusinessResponse create(int ownerId, CreateBusinessRequest request) {
        return businesses.create(ownerId, request.placeId(), request.businessName());
    }

    public List<BusinessResponse> list(int ownerId) {
        return businesses.list(ownerId);
    }

    /** The one door to a business: its owner's active or paused business, or {@link BusinessNotFoundException}. */
    public BusinessResponse require(int ownerId, int businessId) {
        return businesses.find(ownerId, businessId).orElseThrow(BusinessNotFoundException::new);
    }
}
