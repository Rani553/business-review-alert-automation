package com.reviewalert.auth;

/** The fake must follow the same contract as the database store. */
class InMemoryOwnerAccountsTest extends OwnerAccountsContract {

    private final InMemoryOwnerAccounts accounts = new InMemoryOwnerAccounts();

    @Override
    OwnerAccounts accounts() {
        return accounts;
    }
}
