package com.reviewalert.business;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Logs the id and name of every active business at startup. Nothing else. */
@Component
@ConditionalOnProperty(name = "app.log-businesses-on-startup", havingValue = "true", matchIfMissing = true)
public class ActiveBusinessLogger implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ActiveBusinessLogger.class);

    private final BusinessRepository businesses;

    public ActiveBusinessLogger(BusinessRepository businesses) {
        this.businesses = businesses;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (Business business : businesses.findByStatus("active")) {
            log.info("Active business: id={}, name={}", business.getId(), business.getBusinessName());
        }
    }
}
