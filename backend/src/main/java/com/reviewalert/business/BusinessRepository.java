package com.reviewalert.business;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BusinessRepository extends JpaRepository<Business, Integer> {

    List<Business> findByStatus(String status);
}
