package com.reviewalert.telegram;

import com.reviewalert.business.InMemoryOwnerBusinesses;

/** The store contract on the in-memory fake: no Docker. */
class InMemoryTelegramLinksTest extends TelegramLinksContract {

    private final InMemoryOwnerBusinesses businesses = new InMemoryOwnerBusinesses();
    private final InMemoryTelegramLinks links = new InMemoryTelegramLinks(businesses);
    private int nextOwner = 1;

    @Override
    TelegramLinks links() {
        return links;
    }

    @Override
    int newOwner() {
        return nextOwner++;
    }

    @Override
    int newBusiness(int ownerId, String name, String status) {
        return businesses.seed(ownerId, name, "place-" + name, null, status);
    }

    @Override
    String chatOf(int businessId) {
        return businesses.chatOf(businessId);
    }

    @Override
    void setStatus(int businessId, String status) {
        businesses.setStatus(businessId, status);
    }

    @Override
    int openTokens(int businessId) {
        return links.openCount(businessId);
    }
}
