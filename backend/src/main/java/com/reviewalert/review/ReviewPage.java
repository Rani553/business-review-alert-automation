package com.reviewalert.review;

import java.util.List;

/** One page of reviews. {@code page} starts at 0. */
public record ReviewPage(List<ReviewItem> items, int page, int size, long totalElements, int totalPages) {
}
