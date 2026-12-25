package com.reviewalert.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class MeController {

    private final OwnerAccounts accounts;

    public MeController(OwnerAccounts accounts) {
        this.accounts = accounts;
    }

    /**
     * A token whose subject is not an owner id, or whose owner no longer exists, is refused like any
     * other bad token: the exception is turned into the standard 401 by the security filters.
     */
    @GetMapping("/api/me")
    MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        OwnerAccount owner = accounts.findById(ownerIdOf(jwt)).orElseThrow(() -> new BadCredentialsException("owner"));
        return new MeResponse(owner.id(), owner.email());
    }

    private static int ownerIdOf(Jwt jwt) {
        try {
            return Integer.parseInt(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new BadCredentialsException("subject");
        }
    }
}
