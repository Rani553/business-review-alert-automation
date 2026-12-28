package com.reviewalert.review;

import java.util.Collection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * The review query of the owner API. A plain {@link Repository}, so there is no findById or
 * findAll: the only way in is a query that names the owner. {@link ReviewRepository}, which the
 * hourly job uses, is not touched.
 */
public interface OwnerReviewRepository extends Repository<Review, Integer> {

    @Query(value = """
            select r from Review r
            where r.businessId = :businessId
              and exists (select b.id from Business b
                          where b.id = :businessId and b.ownerId = :ownerId and b.status in :statuses)
            order by r.reviewedAt desc nulls last, r.createdAt desc, r.id desc
            """,
            countQuery = """
            select count(r) from Review r
            where r.businessId = :businessId
              and exists (select b.id from Business b
                          where b.id = :businessId and b.ownerId = :ownerId and b.status in :statuses)
            """)
    Page<Review> findPageForOwner(@Param("ownerId") Integer ownerId, @Param("businessId") Integer businessId,
            @Param("statuses") Collection<String> statuses, Pageable pageable);
}
