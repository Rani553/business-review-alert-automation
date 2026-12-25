package com.reviewalert.auth;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OwnerRepository extends JpaRepository<Owner, Integer> {

    Optional<Owner> findByEmail(String email);
}
