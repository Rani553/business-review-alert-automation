package com.reviewalert.business;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.Repository;

/**
 * The queries of the owner API. Every one of them has the owner id in its condition. It is a plain
 * {@link Repository}, not a JpaRepository, so it carries no findById, getReferenceById, deleteById
 * or findAll: there is no way to reach a business by its id alone. {@link BusinessRepository}, which
 * the scheduler uses, is not touched.
 */
public interface OwnerBusinessRepository extends Repository<Business, Integer> {

    /** Saves a new business. The insert runs at once (identity id), so a unique violation is thrown here. */
    <S extends Business> S save(S business);

    List<Business> findByOwnerIdAndStatusInOrderByCreatedAtDescIdDesc(Integer ownerId, Collection<String> statuses);

    Optional<Business> findByIdAndOwnerIdAndStatusIn(Integer id, Integer ownerId, Collection<String> statuses);

    boolean existsByOwnerIdAndPlaceIdAndStatusIn(Integer ownerId, String placeId, Collection<String> statuses);
}
