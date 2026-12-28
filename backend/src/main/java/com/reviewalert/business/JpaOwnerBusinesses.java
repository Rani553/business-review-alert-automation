package com.reviewalert.business;

import java.util.List;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** {@link OwnerBusinesses} on PostgreSQL. Each call is its own short transaction. */
@Component
public class JpaOwnerBusinesses implements OwnerBusinesses {

    /** The statuses an owner can see. A deleted business is gone for the API. */
    static final List<String> VISIBLE = List.of("active", "paused");

    private final OwnerBusinessRepository businesses;

    public JpaOwnerBusinesses(OwnerBusinessRepository businesses) {
        this.businesses = businesses;
    }

    @Override
    public BusinessResponse create(int ownerId, String placeId, String businessName) {
        if (businesses.existsByOwnerIdAndPlaceIdAndStatusIn(ownerId, placeId, VISIBLE)) {
            throw new DuplicatePlaceException();
        }
        Business saved;
        try {
            saved = businesses.saveAndFlush(Business.forOwner(ownerId, businessName, placeId));
        } catch (DataIntegrityViolationException e) {
            // The unique index (V4) also catches two creates that arrive at the same moment.
            if (businesses.existsByOwnerIdAndPlaceIdAndStatusIn(ownerId, placeId, VISIBLE)) {
                throw new DuplicatePlaceException();
            }
            throw e;
        }
        // Read it back: created_at is filled by the database, so the saved object does not have it.
        return find(ownerId, saved.getId()).orElseThrow(() -> new IllegalStateException("business not found after save"));
    }

    @Override
    public List<BusinessResponse> list(int ownerId) {
        return businesses.findByOwnerIdAndStatusInOrderByCreatedAtDescIdDesc(ownerId, VISIBLE).stream()
                .map(JpaOwnerBusinesses::toResponse).toList();
    }

    @Override
    public Optional<BusinessResponse> find(int ownerId, int id) {
        return businesses.findByIdAndOwnerIdAndStatusIn(id, ownerId, VISIBLE).map(JpaOwnerBusinesses::toResponse);
    }

    @Override
    @Transactional
    public Optional<BusinessResponse> updateStatus(int ownerId, int id, String status) {
        return businesses.findByIdAndOwnerIdAndStatusIn(id, ownerId, VISIBLE).map(business -> {
            business.setStatus(status);
            return toResponse(business);
        });
    }

    private static BusinessResponse toResponse(Business business) {
        String chatId = business.getTelegramChatId();
        return new BusinessResponse(business.getId(), business.getBusinessName(), business.getPlaceId(),
                business.getStatus(), chatId != null && !chatId.isBlank(), business.getCreatedAt());
    }
}
