package com.reviewalert.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * The owner behind a request. The id comes only from the token subject, never from the path, the
 * query or the body. A token whose subject is not an owner id, or whose owner no longer exists, is
 * refused like any other bad token (the security filters turn the exception into the standard 401).
 */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class CurrentOwner {

    private final OwnerAccounts accounts;

    public CurrentOwner(OwnerAccounts accounts) {
        this.accounts = accounts;
    }

    public int requireId(Jwt jwt) {
        int id;
        try {
            id = Integer.parseInt(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new BadCredentialsException("subject");
        }
        accounts.findById(id).orElseThrow(() -> new BadCredentialsException("owner"));
        return id;
    }
}
