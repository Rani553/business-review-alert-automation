package com.reviewalert.business;

import java.time.Instant;

import org.springframework.test.util.ReflectionTestUtils;

/** Builds a {@link Business} as the database would give it back: with an id and a signup time. */
final class Businesses {

    static final Instant SIGNUP = Instant.parse("2026-01-01T00:00:00Z");

    private Businesses() {
    }

    static Business saved(int id, String name, String placeId, String chatId, Instant createdAt) {
        Business business = new Business(name, placeId, chatId);
        ReflectionTestUtils.setField(business, "id", id);
        ReflectionTestUtils.setField(business, "createdAt", createdAt);
        return business;
    }

    static Business withChat(int id, String chatId) {
        return saved(id, "Test Business " + id, "place-" + id, chatId, SIGNUP);
    }
}
