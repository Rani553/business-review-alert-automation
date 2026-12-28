package com.reviewalert.business;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * The queries of the owner API. Every one of them has the owner id in its condition: there is no
 * query here that finds a business by its id alone. {@link BusinessRepository}, which the
 * scheduler uses, is not touched.
 */
public interface OwnerBusinessRepository extends JpaRepository<Business, Integer> {

    List<Business> findByOwnerIdAndStatusInOrderByCreatedAtDescIdDesc(Integer ownerId, Collection<String> statuses);

    Optional<Business> findByIdAndOwnerIdAndStatusIn(Integer id, Integer ownerId, Collection<String> statuses);

    boolean existsByOwnerIdAndPlaceIdAndStatusIn(Integer ownerId, String placeId, Collection<String> statuses);
}
