package com.reviewalert.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * True when Telegram polling is switched on and the app is not in run-once mode. A blank switch
 * means its default (off), like the other switches.
 */
class PollingEnabledCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        boolean polling = context.getEnvironment().getProperty("app.telegram.polling.enabled", Boolean.class, false);
        boolean runOnce = context.getEnvironment().getProperty("app.run-once", Boolean.class, false);
        return polling && !runOnce;
    }
}
