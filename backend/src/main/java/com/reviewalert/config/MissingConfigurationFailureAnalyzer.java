package com.reviewalert.config;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

public class MissingConfigurationFailureAnalyzer extends AbstractFailureAnalyzer<MissingConfigurationException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, MissingConfigurationException cause) {
        String names = String.join(", ", cause.getNames());
        String description = cause.getNames().size() == 1
                ? "The required setting " + names + " is not set."
                : "The required settings " + names + " are not set.";
        return new FailureAnalysis(description, action(cause), cause);
    }

    private static String action(MissingConfigurationException cause) {
        String asVariable = cause.getNames().size() == 1 ? "it as an environment variable," : "them as environment variables,";
        String action = "Add " + String.join(", ", cause.getNames()) + " to the .env file in the repo root "
                + "(see .env.example), or set " + asVariable + " then start the app again.";
        if (cause.getNames().stream().anyMatch(RequiredSettingsPostProcessor.JOB_KEYS::contains)) {
            action += " The hourly job and run-once mode need these keys. For normal local development "
                    + "set APP_SCHEDULER_ENABLED=false.";
        }
        if (cause.getNames().contains(RequiredSettingsPostProcessor.JWT_SECRET)) {
            action += " JWT_SECRET signs the login tokens, needs at least "
                    + RequiredSettingsPostProcessor.JWT_SECRET_MIN_BYTES + " bytes, and is only needed when the web "
                    + "server starts (not in run-once mode). " + SecretHint.HOW_TO_MAKE_ONE;
        }
        return action;
    }
}
