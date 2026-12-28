package com.reviewalert.place;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;

import com.reviewalert.config.InvalidRequestException;
import com.reviewalert.provider.PlaceResult;
import com.reviewalert.provider.PlaceSearchProvider;

/** Checks the search text, counts the search against the owner's hour, then asks the provider. */
@Service
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class PlaceSearchService {

    static final int MIN_LENGTH = 3;
    static final int MAX_LENGTH = 100;
    static final int MAX_RESULTS = 5;

    private final PlaceSearchProvider provider;
    private final PlaceSearchLimiter limiter;

    public PlaceSearchService(PlaceSearchProvider provider, PlaceSearchLimiter limiter) {
        this.provider = provider;
        this.limiter = limiter;
    }

    public List<PlaceResult> search(int ownerId, String rawQuery) {
        String query = validated(rawQuery);
        limiter.acquire(ownerId);
        return provider.search(query).stream().limit(MAX_RESULTS).toList();
    }

    private static String validated(String rawQuery) {
        if (rawQuery == null) {
            throw new InvalidRequestException("q", "is required");
        }
        String query = rawQuery.strip();
        int length = query.codePointCount(0, query.length());
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            throw new InvalidRequestException("q", "must be 3 to 100 characters");
        }
        return query;
    }
}
