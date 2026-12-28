package com.reviewalert.business;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reviewalert.auth.CurrentOwner;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/businesses")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class BusinessController {

    private final CurrentOwner currentOwner;
    private final BusinessService businesses;

    public BusinessController(CurrentOwner currentOwner, BusinessService businesses) {
        this.currentOwner = currentOwner;
        this.businesses = businesses;
    }

    @PostMapping
    ResponseEntity<BusinessResponse> create(@Valid @RequestBody CreateBusinessRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED).body(businesses.create(currentOwner.requireId(jwt), request));
    }

    @GetMapping
    List<BusinessResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return businesses.list(currentOwner.requireId(jwt));
    }

    @GetMapping("/{id}")
    BusinessResponse get(@PathVariable int id, @AuthenticationPrincipal Jwt jwt) {
        return businesses.require(currentOwner.requireId(jwt), id);
    }

    @PatchMapping("/{id}")
    BusinessResponse changeStatus(@PathVariable int id, @RequestBody UpdateStatusRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return businesses.changeStatus(currentOwner.requireId(jwt), id, request);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable int id, @AuthenticationPrincipal Jwt jwt) {
        businesses.delete(currentOwner.requireId(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
