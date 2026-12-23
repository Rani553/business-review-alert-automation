package com.reviewalert.config;

import java.net.http.HttpClient;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.reviewalert.provider.ReviewProvider;
import com.reviewalert.provider.SerpApiReviewProvider;

@Configuration
@EnableConfigurationProperties(SerpApiProperties.class)
public class SerpApiConfig {

    @Bean
    ReviewProvider reviewProvider(SerpApiProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.timeout());
        RestClient restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
        return new SerpApiReviewProvider(restClient, properties.apiKey());
    }
}
