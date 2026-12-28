package com.reviewalert.provider;

/** One place found on Google Maps. Everything except the place id may be missing. */
public record PlaceResult(String placeId, String title, String address, Double rating, Integer reviewsCount) {
}
