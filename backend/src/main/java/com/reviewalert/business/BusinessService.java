package com.reviewalert.business;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;

import com.reviewalert.config.InvalidRequestException;

/**
 * The owner API's rules. A business is only ever reached through {@link #require}, which asks for
 * the owner id and the business id together.
 */
@Service
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class BusinessService {

    static final String ACTIVE = "active";
    static final String PAUSED = "paused";
    static final String DELETED = "deleted";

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

    /** Pauses or resumes a business. Only "active" and "paused" are accepted; deleting has its own call. */
    public BusinessResponse changeStatus(int ownerId, int businessId, UpdateStatusRequest request) {
        String status = request.status();
        if (!ACTIVE.equals(status) && !PAUSED.equals(status)) {
            throw new InvalidRequestException("status", "must be active or paused");
        }
        return businesses.updateStatus(ownerId, businessId, status).orElseThrow(BusinessNotFoundException::new);
    }

    /** A soft delete: the status becomes "deleted", the reviews stay, and the scheduler only checks "active". */
    public void delete(int ownerId, int businessId) {
        businesses.updateStatus(ownerId, businessId, DELETED).orElseThrow(BusinessNotFoundException::new);
    }
}
