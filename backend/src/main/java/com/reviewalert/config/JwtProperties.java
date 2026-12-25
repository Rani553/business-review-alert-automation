package com.reviewalert.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the login tokens. The secret comes from JWT_SECRET and is only needed when the web
 * server starts. The tokens are valid for 24 hours (decision 30).
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, @DefaultValue("24h") Duration expiry) {

    /** Never prints the secret. */
    @Override
    public String toString() {
        boolean set = secret != null && !secret.isBlank();
        return "JwtProperties[expiry=" + expiry + ", secret=" + (set ? "<set>" : "<not set>") + "]";
    }
}
