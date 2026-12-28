package com.reviewalert.review;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reviewalert.auth.CurrentOwner;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ReviewController {

    private final CurrentOwner currentOwner;
    private final ReviewService reviews;

    public ReviewController(CurrentOwner currentOwner, ReviewService reviews) {
        this.currentOwner = currentOwner;
        this.reviews = reviews;
    }

    @GetMapping("/api/businesses/{id}/reviews")
    ReviewPage reviews(@PathVariable int id, @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", required = false) Integer size, @AuthenticationPrincipal Jwt jwt) {
        return reviews.page(currentOwner.requireId(jwt), id, page, size);
    }
}
