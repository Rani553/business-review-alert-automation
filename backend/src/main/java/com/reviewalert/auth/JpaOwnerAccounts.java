package com.reviewalert.auth;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/** {@link OwnerAccounts} on PostgreSQL. Each call is its own short transaction. */
@Component
public class JpaOwnerAccounts implements OwnerAccounts {

    private final OwnerRepository owners;

    public JpaOwnerAccounts(OwnerRepository owners) {
        this.owners = owners;
    }

    @Override
    public Optional<OwnerAccount> findByEmail(String email) {
        return owners.findByEmail(email).map(JpaOwnerAccounts::toAccount);
    }

    @Override
    public Optional<OwnerAccount> findById(int id) {
        return owners.findById(id).map(JpaOwnerAccounts::toAccount);
    }

    @Override
    public OwnerAccount create(String email, String passwordHash) {
        try {
            return toAccount(owners.saveAndFlush(new Owner(email, passwordHash)));
        } catch (DataIntegrityViolationException e) {
            // The unique constraint also catches two signups that arrive at the same moment.
            if (owners.findByEmail(email).isPresent()) {
                throw new EmailAlreadyRegisteredException();
            }
            throw e;
        }
    }

    private static OwnerAccount toAccount(Owner owner) {
        return new OwnerAccount(owner.getId(), owner.getEmail(), owner.getPasswordHash(), owner.getCreatedAt());
    }
}
