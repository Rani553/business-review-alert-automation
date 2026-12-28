package com.reviewalert.place;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reviewalert.auth.CurrentOwner;
import com.reviewalert.provider.PlaceResult;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class PlaceSearchController {

    private final CurrentOwner currentOwner;
    private final PlaceSearchService places;

    public PlaceSearchController(CurrentOwner currentOwner, PlaceSearchService places) {
        this.currentOwner = currentOwner;
        this.places = places;
    }

    @GetMapping("/api/places/search")
    List<PlaceResult> search(@RequestParam(name = "q", required = false) String q, @AuthenticationPrincipal Jwt jwt) {
        return places.search(currentOwner.requireId(jwt), q);
    }
}
