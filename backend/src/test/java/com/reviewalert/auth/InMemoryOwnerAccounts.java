package com.reviewalert.auth;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * A fake {@link OwnerAccounts} for the HTTP and service tests. It enforces the same rules as the
 * database: the email is unique, and it must already be lowercase.
 */
public final class InMemoryOwnerAccounts implements OwnerAccounts {

    private final Map<String, OwnerAccount> byEmail = new LinkedHashMap<>();
    private int nextId = 1;

    @Override
    public synchronized Optional<OwnerAccount> findByEmail(String email) {
        return Optional.ofNullable(byEmail.get(email));
    }

    @Override
    public synchronized Optional<OwnerAccount> findById(int id) {
        return byEmail.values().stream().filter(account -> account.id() == id).findFirst();
    }

    @Override
    public synchronized OwnerAccount create(String email, String passwordHash) {
        if (!email.equals(email.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("owners_email_lowercase");
        }
        if (byEmail.containsKey(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        OwnerAccount account = new OwnerAccount(nextId++, email, passwordHash, Instant.now());
        byEmail.put(email, account);
        return account;
    }

    /** Deletes an owner, to test a token whose owner no longer exists. */
    public synchronized void remove(String email) {
        byEmail.remove(email);
    }

    public synchronized int count() {
        return byEmail.size();
    }
}
