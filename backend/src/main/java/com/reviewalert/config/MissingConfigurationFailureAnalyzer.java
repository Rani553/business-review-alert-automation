package com.reviewalert.config;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

public class MissingConfigurationFailureAnalyzer extends AbstractFailureAnalyzer<MissingConfigurationException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, MissingConfigurationException cause) {
        return new FailureAnalysis(
                "The required setting " + cause.getName() + " is not set.",
                "Add " + cause.getName() + " to the .env file in the repo root (see .env.example), "
                        + "or set it as an environment variable, then start the app again.",
                cause);
    }
}
