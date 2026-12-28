package com.reviewalert.review;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;

import com.reviewalert.business.BusinessService;
import com.reviewalert.config.InvalidRequestException;

/** Checks the paging and hands out the reviews of a business that belongs to the caller. */
@Service
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ReviewService {

    static final int DEFAULT_SIZE = 20;
    static final int MAX_SIZE = 50;

    private final BusinessService businesses;
    private final BusinessReviews reviews;

    public ReviewService(BusinessService businesses, BusinessReviews reviews) {
        this.businesses = businesses;
        this.reviews = reviews;
    }

    public ReviewPage page(int ownerId, int businessId, Integer page, Integer size) {
        int pageNumber = page == null ? 0 : page;
        int pageSize = size == null ? DEFAULT_SIZE : size;
        if (pageNumber < 0) {
            throw new InvalidRequestException("page", "must be 0 or more");
        }
        if (pageSize < 1 || pageSize > MAX_SIZE) {
            throw new InvalidRequestException("size", "must be 1 to 50");
        }
        businesses.require(ownerId, businessId);
        return reviews.page(ownerId, businessId, pageNumber, pageSize);
    }
}
