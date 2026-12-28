package com.reviewalert.telegram;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reviewalert.auth.CurrentOwner;
import com.reviewalert.business.BusinessService;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class TelegramLinkController {

    private final CurrentOwner currentOwner;
    private final BusinessService businesses;
    private final TelegramLinkService links;

    public TelegramLinkController(CurrentOwner currentOwner, BusinessService businesses, TelegramLinkService links) {
        this.currentOwner = currentOwner;
        this.businesses = businesses;
        this.links = links;
    }

    /** The link is in this answer and nowhere else: there is no way to read it again. */
    @PostMapping("/api/businesses/{id}/telegram-link")
    ResponseEntity<CreatedLink> createLink(@PathVariable int id, @AuthenticationPrincipal Jwt jwt) {
        int ownerId = currentOwner.requireId(jwt);
        businesses.require(ownerId, id);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(links.createLink(ownerId, id));
    }

    /** Disconnects the chat and drops the open link. Fine to call when nothing is connected. */
    @DeleteMapping("/api/businesses/{id}/telegram")
    ResponseEntity<Void> unlink(@PathVariable int id, @AuthenticationPrincipal Jwt jwt) {
        int ownerId = currentOwner.requireId(jwt);
        businesses.require(ownerId, id);
        links.unlink(ownerId, id);
        return ResponseEntity.noContent().build();
    }
}
