package com.reviewalert.review;

import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, Integer> {

    /** Every saved review id of one business, with no limit (decision 19). Rows without an id are left out. */
    @Query("select r.reviewId from Review r where r.businessId = :businessId and r.reviewId is not null")
    Set<String> findReviewIdsByBusinessId(@Param("businessId") Integer businessId);
}
