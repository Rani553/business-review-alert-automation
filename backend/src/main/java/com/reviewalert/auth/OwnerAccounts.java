package com.reviewalert.auth;

import java.util.Optional;

/**
 * Where the owner accounts are kept. Emails are always passed in already normalised (trimmed and
 * lowercase). The auth logic depends only on this interface, so it is tested without a database.
 */
public interface OwnerAccounts {

    Optional<OwnerAccount> findByEmail(String email);

    Optional<OwnerAccount> findById(int id);

    /**
     * @throws EmailAlreadyRegisteredException when another owner has this email
     */
    OwnerAccount create(String email, String passwordHash);
}
