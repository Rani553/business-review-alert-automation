package com.reviewalert.config;

import java.net.http.HttpClient;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.reviewalert.provider.PlaceSearchProvider;
import com.reviewalert.provider.SerpApiPlaceSearchProvider;

/** The place search uses the same SerpApi settings as the review provider. The key is checked at call time. */
@Configuration
@EnableConfigurationProperties(PlaceSearchProperties.class)
public class PlaceSearchConfig {

    @Bean
    PlaceSearchProvider placeSearchProvider(SerpApiProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.timeout());
        RestClient restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
        return new SerpApiPlaceSearchProvider(restClient, properties.apiKey());
    }
}
