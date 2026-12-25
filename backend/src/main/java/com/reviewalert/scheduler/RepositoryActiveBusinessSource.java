package com.reviewalert.scheduler;

import java.util.List;

import org.springframework.stereotype.Component;

import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessRepository;

@Component
public class RepositoryActiveBusinessSource implements ActiveBusinessSource {

    private final BusinessRepository businesses;

    public RepositoryActiveBusinessSource(BusinessRepository businesses) {
        this.businesses = businesses;
    }

    @Override
    public List<Business> active() {
        return businesses.findByStatus("active");
    }
}
