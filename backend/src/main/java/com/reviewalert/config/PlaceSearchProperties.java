package com.reviewalert.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** How many place searches one owner may make per hour. Every search spends a real SerpApi search. */
@ConfigurationProperties(prefix = "app.place-search")
public record PlaceSearchProperties(@DefaultValue("10") int maxPerHour) {

    public PlaceSearchProperties {
        if (maxPerHour < 1) {
            throw new IllegalArgumentException("app.place-search.max-per-hour must be at least 1");
        }
    }
}
